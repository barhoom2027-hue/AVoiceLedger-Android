const CORS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type"
};

const API_BASE = "https://generativelanguage.googleapis.com/v1beta/models";
const DEFAULT_MODEL = "gemini-3.8-flash";
const FALLBACK_MODELS = ["gemini-3.5-flash-lite"];

const MAX_AUDIO_BYTES = 12 * 1024 * 1024;
const MAX_TRANSCRIPT_CHARS = 5000;

function reply(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: { ...CORS, "Content-Type": "application/json; charset=utf-8" }
  });
}

function fail(status, error, details) {
  return reply({ success: false, error, ...(details ? { details } : {}) }, status);
}

function httpError(status, message) {
  const error = new Error(message);
  error.status = status;
  return error;
}

function base64(buffer) {
  const bytes = new Uint8Array(buffer);
  let binary = "";
  for (let i = 0; i < bytes.length; i += 8192) {
    binary += String.fromCharCode(...bytes.subarray(i, i + 8192));
  }
  return btoa(binary);
}

function normalizeCustomers(value) {
  if (Array.isArray(value)) {
    return value.map(v => String(v).trim()).filter(Boolean);
  }
  return String(value || "").split(/[,،\n]/).map(v => v.trim()).filter(Boolean);
}

function buildPrompt(transcript, customers) {
  return [
    "أنت مساعد متخصص في فهم اللهجة اليمنية والعربية وتسجيل عمليات الديون.",
    "حلل النص أو التسجيل الصوتي المرفق دون اختراع أي معلومة.",
    "",
    "قائمة العملاء المعروفة:",
    customers.length ? customers.join("، ") : "(لا توجد قائمة عملاء)",
    "",
    "النص:",
    transcript || "(لا يوجد نص، استخرج الكلام من التسجيل الصوتي المرفق)",
    "",
    "أعد JSON فقط بهذه الحقول:",
    "{",
    '  "transcript": "النص كما ورد",',
    '  "customerName": null,',
    '  "amount": null,',
    '  "operations": [',
    '    { "description": "وصف العملية", "amount": null, "direction": "له أو عليه أو null", "paymentType": "نقداً أو آجل أو null", "items": [] }',
    '  ],',
    '  "items": [',
    '    { "name": "اسم الصنف", "quantity": 1, "unitPrice": 0, "total": 0 }',
    '  ],',
    '  "currency": null,',
    '  "direction": null,',
    '  "paymentType": null,',
    '  "description": null,',
    '  "needsConfirmation": [],',
    '  "confidence": "low"',
    "}",
    "",
    "قسّم التسجيل إلى عمليات مالية مستقلة، بحد أقصى 50 عملية داخل operations.",
    "افصل كل عملية عند تغير اتجاه الدين أو عند ذكر حدث مالي جديد؛ لا تدمج عمليات مختلفة لمجرد أنها تخص العميل نفسه.",
    "لكل عملية حدّد description وamount وdirection وpaymentType وitems بصورة مستقلة. الاتجاه إما له أو عليه أو null، وطريقة الدفع إما نقداً أو آجل أو null.",
    "قد تحتوي العملية الواحدة على عدة أصناف داخل items؛ لا تعامل كل صنف كعملية مالية مستقلة تلقائياً.",
    "اسم العميل واحد للتسجيل كله. لا تنقل اتجاه أو طريقة دفع من عملية إلى أخرى، ولا تخترع مبالغ أو بيانات غير منطوقة.",
    'direction يجب أن تكون "له" أو "عليه" أو null.',
    'paymentType يجب أن تكون "نقداً" أو "آجل" أو null.',
    "amount هو الإجمالي النهائي لجميع البنود فقط عندما تكون كل أسعار البنود واضحة، وإلا null.",
    "items مصفوفة بكل الأصناف والخدمات المذكورة، دون حد 10 عناصر. لكل عنصر: name اسم واضح، quantity كمية رقمية، unitPrice سعر الوحدة، total حاصل الكمية في سعر الوحدة.",
    "لا تدمج صنفين مختلفين. لا تسقط أي صنف حتى لو تكرر. لا تخترع كمية أو سعراً أو إجمالياً؛ استخدم null للقيمة غير الواضحة وأضفها إلى needsConfirmation.",
    "إذا ذكر المتحدث سعراً إجمالياً للصنف دون سعر وحدة، ضع quantity=1 وunitPrice=السعر وtotal=السعر فقط إذا كان هذا التفسير واضحاً.",
    "تكاليف النقل والخصم والضريبة تعامل كبنود مستقلة بأسماء واضحة وإشارة مناسبة في الاسم. لا تخلطها مع أسعار السلع.",
    "تحقق حسابياً من total لكل بند = quantity × unitPrice. amount = مجموع totals الصحيحة فقط إذا اكتملت جميع البنود.",
    "currency رمز العملة إن ذُكرت (YER, SAR, USD) أو null.",
    "إذا لم تكن المعلومة واضحة استخدم null وأضف اسم الحقل إلى needsConfirmation.",
    "لا تعتبر ذكر اسم العميل أو المبلغ دليلاً على اتجاه الدين.",
    "confidence: low أو medium أو high حسب وضوح التسجيل.",
    "لا تحفظ أي عملية مالية."
  ].join("\n");
}

function normalizeData(raw) {
  const data = raw && typeof raw === "object" ? raw : {};
  const amount = typeof data.amount === "number"
    ? data.amount
    : data.amount === null || data.amount === undefined || data.amount === ""
      ? null
      : Number(String(data.amount).replace(/[^\d.-]/g, "")) || null;

  return {
    transcript: typeof data.transcript === "string" ? data.transcript : "",
    customerName: data.customerName ? String(data.customerName) : null,
    amount,
    items: Array.isArray(data.items) ? data.items.slice(0, 100).map(item => {
      const row = item && typeof item === "object" ? item : {};
      const numeric = value => value === null || value === undefined || value === "" ? null : Number(value);
      const quantity = numeric(row.quantity);
      const unitPrice = numeric(row.unitPrice);
      const total = numeric(row.total);
      return {
        name: String(row.name || "").trim(),
        quantity: Number.isFinite(quantity) && quantity > 0 ? quantity : null,
        unitPrice: Number.isFinite(unitPrice) && unitPrice >= 0 ? unitPrice : null,
        total: Number.isFinite(total) && total >= 0 ? total : null
      };
    }).filter(item => item.name) : [],
    currency: data.currency ? String(data.currency).toUpperCase() : null,
    direction: data.direction === "له" || data.direction === "عليه" ? data.direction : null,
    paymentType: data.paymentType === "نقداً" || data.paymentType === "آجل" ? data.paymentType : null,
    description: data.description ? String(data.description) : null,
    operations: Array.isArray(data.operations) ? data.operations.slice(0, 50).map(operation => {
      const row = operation && typeof operation === "object" ? operation : {};
      const rawAmount = row.amount;
      const amount = rawAmount === null || rawAmount === undefined || rawAmount === "" ? null : Number(String(rawAmount).replace(/[^\\d.-]/g, ""));
      const direction = row.direction === "له" || row.direction === "عليه" ? row.direction : null;
      const paymentType = row.paymentType === "نقداً" || row.paymentType === "آجل" ? row.paymentType : null;
      const items = Array.isArray(row.items) ? row.items.slice(0, 100).map(item => {
        const it = item && typeof item === "object" ? item : {};
        const num = value => value === null || value === undefined || value === "" ? null : Number(value);
        const q = num(it.quantity), p = num(it.unitPrice), t = num(it.total);
        return { name: String(it.name || "").trim(), quantity: Number.isFinite(q) && q > 0 ? q : null,
          unitPrice: Number.isFinite(p) && p >= 0 ? p : null, total: Number.isFinite(t) && t >= 0 ? t : null };
      }).filter(it => it.name) : [];
      return { description: String(row.description || "").trim(),
        amount: Number.isFinite(amount) && amount > 0 ? amount : null, direction, paymentType, items };
    }) : [],
    needsConfirmation: Array.isArray(data.needsConfirmation) ? data.needsConfirmation : [],
    confidence: ["high", "medium"].includes(data.confidence) ? data.confidence : "low"
  };
}

function parseModelOutput(json) {
  const parts = json?.candidates?.[0]?.content?.parts || [];
  const output = parts.map(part => part.text || "").join("").trim();
  if (!output) return { ok: false };

  // Gemini may wrap JSON in Markdown or add a short preface. Extract the
  // outermost JSON object before parsing instead of rejecting valid content.
  const candidates = [output];
  const firstBrace = output.indexOf("{");
  const lastBrace = output.lastIndexOf("}");
  if (firstBrace >= 0 && lastBrace > firstBrace) {
    candidates.push(output.slice(firstBrace, lastBrace + 1));
  }

  for (const candidate of candidates) {
    const cleaned = candidate
      .replace(/^\s*```(?:json)?\s*/i, "")
      .replace(/\s*```\s*$/i, "")
      .trim();
    try {
      const parsed = JSON.parse(cleaned);
      if (parsed && typeof parsed === "object" && !Array.isArray(parsed)) {
        return { ok: true, data: normalizeData(parsed) };
      }
    } catch (_) {
      // Try the next candidate.
    }
  }

  return { ok: false };
}

async function readInput(request) {
  const contentType = (request.headers.get("content-type") || "").toLowerCase();

  if (contentType.includes("multipart/form-data")) {
    const form = await request.formData();
    const audioFile = form.get("audio");
    let audio = null;

    if (audioFile && typeof audioFile.arrayBuffer === "function") {
      if (audioFile.size === 0 || audioFile.size > MAX_AUDIO_BYTES) {
        throw httpError(413, "Invalid audio size");
      }
      const mimeType = audioFile.type || "audio/mp4";
      if (!mimeType.startsWith("audio/")) throw httpError(400, "Invalid audio format");
      audio = { mimeType, data: base64(await audioFile.arrayBuffer()) };
    }

    return {
      transcript: String(form.get("transcript") || "").trim(),
      customers: normalizeCustomers(form.get("customers")),
      model: String(form.get("model") || "").trim() || null,
      audio
    };
  }

  let body;
  try {
    body = await request.json();
  } catch {
    throw httpError(400, "Invalid JSON body");
  }
  if (!body || typeof body !== "object") throw httpError(400, "Invalid JSON body");

  let audio = null;
  const rawAudio = body.audio || body.audioBase64;
  if (rawAudio) {
    let data = rawAudio;
    let mimeType = body.mimeType || body.audioMimeType || "audio/mp4";
    if (typeof rawAudio === "object") {
      data = rawAudio.data || rawAudio.base64 || "";
      mimeType = rawAudio.mimeType || mimeType;
    }
    data = String(data).replace(/^data:[^;]+;base64,/, "");
    if (!data) throw httpError(400, "Invalid audio payload");
    if (data.length * 0.75 > MAX_AUDIO_BYTES) throw httpError(413, "Invalid audio size");
    if (!String(mimeType).startsWith("audio/")) throw httpError(400, "Invalid audio format");
    audio = { mimeType: String(mimeType), data };
  }

  return {
    transcript: String(body.transcript || "").trim(),
    customers: normalizeCustomers(body.customers),
    model: body.model ? String(body.model).trim() : null,
    audio
  };
}

async function callGemini(env, model, parts) {
  const response = await fetch(API_BASE + "/" + model + ":generateContent", {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      "x-goog-api-key": env.GEMINI_API_KEY
    },
    body: JSON.stringify({
      contents: [{ role: "user", parts }],
      generationConfig: { responseMimeType: "application/json", temperature: 0.1 }
    })
  });

  const raw = await response.text();
  let json = null;
  try { json = JSON.parse(raw); } catch {}

  if (response.ok) return { ok: true, json };

  const message = json?.error?.message || "HTTP " + response.status;
  const lower = String(message).toLowerCase();
  const modelProblem = response.status === 404 ||
    (response.status === 400 && lower.includes("model"));
  return {
    ok: false,
    message,
    retryable: modelProblem || response.status === 429 || response.status === 503
  };
}

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") return new Response(null, { headers: CORS });
    if (request.method === "GET") {
      return reply({ status: "ready", service: "VoiceLedger AI", model: DEFAULT_MODEL });
    }
    if (request.method !== "POST") return fail(405, "Method not allowed");
    if (!env.GEMINI_API_KEY) return fail(500, "GEMINI_API_KEY is missing");

    let input;
    try {
      input = await readInput(request);
    } catch (error) {
      return fail(error.status || 400, error.message || "Invalid request body");
    }

    if (!input.transcript && !input.audio) return fail(400, "transcript or audio is required");
    if (input.transcript.length > MAX_TRANSCRIPT_CHARS) return fail(413, "Transcript too long");

    const parts = [{ text: buildPrompt(input.transcript, input.customers) }];
    if (input.audio) parts.push({ inlineData: { mimeType: input.audio.mimeType, data: input.audio.data } });

    const models = [...new Set([input.model, env.GEMINI_MODEL, DEFAULT_MODEL, ...FALLBACK_MODELS].filter(Boolean))];
    const attempted = [];

    for (const model of models) {
      const result = await callGemini(env, model, parts);
      if (result.ok) {
        const parsed = parseModelOutput(result.json);
        if (!parsed.ok) return fail(502, "Invalid JSON from AI", parsed.raw);
        return reply({ success: true, model, data: parsed.data });
      }
      attempted.push(model + ": " + result.message);
      if (!result.retryable) break;
    }

    return fail(502, "Gemini request failed", attempted.join(" | "));
  }
};
