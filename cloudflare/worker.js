const CORS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type, Authorization"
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
      const amount = rawAmount === null || rawAmount === undefined || rawAmount === "" ? null : Number(String(rawAmount).replace(/[^\d.-]/g, ""));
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


const FIREBASE_PROJECT_ID = "voiceledger-3330f";
let firebaseKeysCache = null;
let firebaseKeysExpiry = 0;

function decodeBase64Url(value) {
  const normalized = value.replace(/-/g, "+").replace(/_/g, "/");
  const padded = normalized + "=".repeat((4 - normalized.length % 4) % 4);
  const binary = atob(padded);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
  return bytes;
}

function decodeJwtPart(value) {
  return JSON.parse(new TextDecoder().decode(decodeBase64Url(value)));
}

async function firebasePublicKeys() {
  if (firebaseKeysCache && Date.now() < firebaseKeysExpiry) return firebaseKeysCache;
  const response = await fetch("https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com");
  if (!response.ok) throw httpError(503, "تعذر التحقق من جلسة Firebase حالياً");
  const data = await response.json();
  firebaseKeysCache = data.keys || [];
  const maxAge = Number((response.headers.get("cache-control") || "").match(/max-age=(\d+)/)?.[1] || 300);
  firebaseKeysExpiry = Date.now() + Math.max(60, maxAge) * 1000;
  return firebaseKeysCache;
}

async function verifyFirebaseToken(request) {
  const authorization = request.headers.get("Authorization") || "";
  const match = authorization.match(/^Bearer (.+)$/i);
  if (!match) throw httpError(401, "يلزم تسجيل الدخول إلى الحساب");
  const token = match[1].trim();
  const parts = token.split(".");
  if (parts.length !== 3) throw httpError(401, "رمز تسجيل الدخول غير صالح");
  let header, claims;
  try {
    header = decodeJwtPart(parts[0]);
    claims = decodeJwtPart(parts[1]);
  } catch {
    throw httpError(401, "رمز تسجيل الدخول غير صالح");
  }
  if (header.alg !== "RS256" || !header.kid) throw httpError(401, "خوارزمية رمز الدخول غير مقبولة");
  const keys = await firebasePublicKeys();
  const jwk = keys.find(key => key.kid === header.kid);
  if (!jwk) throw httpError(401, "انتهت صلاحية مفتاح الجلسة؛ أعد تسجيل الدخول");
  const key = await crypto.subtle.importKey("jwk", jwk, {
    name: "RSASSA-PKCS1-v1_5", hash: "SHA-256"
  }, false, ["verify"]);
  const valid = await crypto.subtle.verify(
    "RSASSA-PKCS1-v1_5", key, decodeBase64Url(parts[2]),
    new TextEncoder().encode(parts[0] + "." + parts[1])
  );
  const now = Math.floor(Date.now() / 1000);
  if (!valid || claims.aud !== FIREBASE_PROJECT_ID ||
      claims.iss !== "https://securetoken.google.com/" + FIREBASE_PROJECT_ID ||
      !claims.sub || claims.sub.length > 128 ||
      !Number.isFinite(claims.exp) || claims.exp <= now ||
      !Number.isFinite(claims.iat) || claims.iat > now + 300) {
    throw httpError(401, "جلسة الدخول غير صالحة أو منتهية؛ أعد تسجيل الدخول");
  }
  return claims;
}

function requireDatabase(env) {
  if (!env.SUBSCRIPTIONS_DB) throw httpError(503, "خدمة الاشتراكات لم تُهيأ بعد");
  return env.SUBSCRIPTIONS_DB;
}

async function getSubscription(db, uid) {
  const user = await db.prepare(
    "SELECT trial_started_at, trial_ends_at FROM subscription_users WHERE uid = ?"
  ).bind(uid).first();
  const paid = await db.prepare(
    "SELECT status, started_at, expires_at FROM subscriptions WHERE uid = ?"
  ).bind(uid).first();
  const now = Math.floor(Date.now() / 1000);
  if (paid && paid.status === "active" && Number(paid.expires_at) > now) {
    return { status: "active", trialStartedAt: user?.trial_started_at || null,
      trialEndsAt: user?.trial_ends_at || null, expiresAt: Number(paid.expires_at) };
  }
  if (user?.trial_started_at && Number(user.trial_ends_at) > now) {
    return { status: "trialing", trialStartedAt: Number(user.trial_started_at),
      trialEndsAt: Number(user.trial_ends_at) };
  }
  const pending = await db.prepare(
    "SELECT id, method, amount, currency, transaction_ref, created_at FROM payment_requests WHERE uid = ? AND status = 'pending' ORDER BY created_at DESC LIMIT 1"
  ).bind(uid).first();
  if (pending) return { status: "pending_payment", trialStartedAt: user?.trial_started_at || null,
    trialEndsAt: user?.trial_ends_at || null, pendingPayment: pending };
  return { status: (user?.trial_started_at || paid) ? "expired" : "trial_available",
    trialStartedAt: user?.trial_started_at ? Number(user.trial_started_at) : null,
    trialEndsAt: user?.trial_ends_at ? Number(user.trial_ends_at) : null,
    expiresAt: paid?.expires_at ? Number(paid.expires_at) : null };
}

async function subscriptionStatus(db, uid) {
  await db.prepare(
    "INSERT OR IGNORE INTO subscription_users (uid, created_at) VALUES (?, ?)"
  ).bind(uid, Math.floor(Date.now() / 1000)).run();
  return getSubscription(db, uid);
}

async function startTrialIfNeeded(db, uid) {
  const now = Math.floor(Date.now() / 1000);
  await db.prepare(
    "INSERT OR IGNORE INTO subscription_users (uid, created_at, trial_started_at, trial_ends_at) VALUES (?, ?, ?, ?)"
  ).bind(uid, now, now, now + 30 * 24 * 60 * 60).run();
  const state = await getSubscription(db, uid);
  if (state.status === "trial_available") {
    await db.prepare(
      "UPDATE subscription_users SET trial_started_at = ?, trial_ends_at = ? WHERE uid = ? AND trial_started_at IS NULL"
    ).bind(now, now + 30 * 24 * 60 * 60, uid).run();
  }
  return getSubscription(db, uid);
}

async function requireVoiceEntitlement(db, uid) {
  const state = await startTrialIfNeeded(db, uid);
  if (state.status !== "trialing" && state.status !== "active") {
    throw httpError(402, "انتهت الفترة المجانية أو لا يوجد اشتراك نشط. افتح صفحة الاشتراك لإرسال طلب الدفع.");
  }
  return state;
}

function isAdmin(claims, env) {
  const expected = String(env.ADMIN_EMAIL || "").trim().toLowerCase();
  return Boolean(expected && claims.email_verified === true &&
    String(claims.email || "").trim().toLowerCase() === expected);
}

async function subscriptionApi(request, env, url, claims) {
  const db = requireDatabase(env);
  const uid = claims.sub;
  if (request.method === "GET" && url.pathname === "/subscription/status") {
    return reply({ success: true, subscription: await subscriptionStatus(db, uid) });
  }
  if (request.method === "POST" && url.pathname === "/subscription/request") {
    const body = await request.json().catch(() => ({}));
    const method = String(body.method || "");
    const currency = String(body.currency || "").toUpperCase();
    const amount = Number(body.amount);
    const transactionRef = String(body.transactionRef || "").trim().slice(0, 120);
    const note = String(body.note || "").trim().slice(0, 500);
    if (!["الكريمي", "كاش", "ون كاش"].includes(method)) throw httpError(400, "اختر وسيلة دفع صحيحة");
    if (!["YER", "USD", "SAR"].includes(currency) || !Number.isFinite(amount) || amount <= 0 || amount > 100000000) {
      throw httpError(400, "أدخل مبلغاً وعملة صحيحين");
    }
    if (transactionRef.length < 4) throw httpError(400, "أدخل رقم أو مرجع عملية الدفع");
    await db.prepare(
      "INSERT OR IGNORE INTO subscription_users (uid, created_at) VALUES (?, ?)"
    ).bind(uid, Math.floor(Date.now() / 1000)).run();
    const state = await getSubscription(db, uid);
    if (state.status === "active") throw httpError(409, "لديك اشتراك نشط بالفعل");
    if (state.status === "trialing") throw httpError(409, "الفترة المجانية ما زالت نشطة؛ يمكنك الاشتراك بعد انتهائها");
    if (state.status === "pending_payment") throw httpError(409, "لديك طلب دفع قيد المراجعة بالفعل");
    const id = crypto.randomUUID();
    const now = Math.floor(Date.now() / 1000);
    await db.prepare(
      "INSERT INTO payment_requests (id, uid, method, amount, currency, transaction_ref, note, status, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, 'pending', ?)"
    ).bind(id, uid, method, amount, currency, transactionRef, note, now).run();
    return reply({ success: true, id, status: "pending_payment", message: "تم إرسال طلب الدفع للمراجعة. لن يتفعل الاشتراك قبل موافقة الإدارة." }, 201);
  }
  if (url.pathname.startsWith("/admin/")) {
    if (!isAdmin(claims, env)) throw httpError(403, "ليس لديك صلاحية إدارة الاشتراكات");
    if (request.method === "GET" && url.pathname === "/admin/payments") {
      const rows = await db.prepare(
        "SELECT id, uid, method, amount, currency, transaction_ref, note, created_at FROM payment_requests WHERE status = 'pending' ORDER BY created_at ASC LIMIT 200"
      ).all();
      return reply({ success: true, requests: rows.results || [] });
    }
    if (request.method === "POST" && url.pathname === "/admin/approve") {
      const body = await request.json().catch(() => ({}));
      const id = String(body.id || "");
      if (!id) throw httpError(400, "معرف طلب الدفع مطلوب");
      const payment = await db.prepare(
        "SELECT id, uid, status FROM payment_requests WHERE id = ?"
      ).bind(id).first();
      if (!payment || payment.status !== "pending") throw httpError(404, "طلب الدفع غير موجود أو تمت مراجعته");
      const now = Math.floor(Date.now() / 1000);
      await db.batch([
        db.prepare("UPDATE payment_requests SET status = 'approved', reviewed_at = ?, reviewed_by = ? WHERE id = ? AND status = 'pending'")
          .bind(now, claims.sub, id),
        db.prepare("INSERT INTO subscriptions (uid, status, started_at, expires_at, updated_at) VALUES (?, 'active', ?, ?, ?) ON CONFLICT(uid) DO UPDATE SET status = 'active', started_at = excluded.started_at, expires_at = excluded.expires_at, updated_at = excluded.updated_at")
          .bind(payment.uid, now, now + 30 * 24 * 60 * 60, now)
      ]);
      return reply({ success: true, status: "active", expiresAt: now + 30 * 24 * 60 * 60 });
    }
    if (request.method === "POST" && url.pathname === "/admin/reject") {
      const body = await request.json().catch(() => ({}));
      const id = String(body.id || "");
      const reason = String(body.reason || "").trim().slice(0, 300);
      if (!id) throw httpError(400, "معرف طلب الدفع مطلوب");
      const result = await db.prepare(
        "UPDATE payment_requests SET status = 'rejected', reviewed_at = ?, reviewed_by = ?, note = CASE WHEN ? = '' THEN note ELSE ? END WHERE id = ? AND status = 'pending'"
      ).bind(Math.floor(Date.now() / 1000), claims.sub, reason, reason, id).run();
      if (!result.meta?.changes) throw httpError(404, "طلب الدفع غير موجود أو تمت مراجعته");
      return reply({ success: true, status: "rejected" });
    }
  }
  throw httpError(404, "المسار غير موجود");
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (request.method === "OPTIONS") return new Response(null, { headers: CORS });
    try {
      if (url.pathname.startsWith("/subscription/") || url.pathname.startsWith("/admin/")) {
        const claims = await verifyFirebaseToken(request);
        return await subscriptionApi(request, env, url, claims);
      }
      if (request.method === "GET" && url.pathname === "/") {
        return reply({ status: "ready", service: "VoiceLedger AI", model: DEFAULT_MODEL });
      }
      if (request.method !== "POST" || (url.pathname !== "/" && url.pathname !== "/analyze")) {
        return fail(404, "المسار غير موجود");
      }
      if (!env.GEMINI_API_KEY) return fail(500, "GEMINI_API_KEY is missing");
      const claims = await verifyFirebaseToken(request);
      const db = requireDatabase(env);
      await requireVoiceEntitlement(db, claims.sub);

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
          if (!parsed.ok) return fail(502, "Invalid JSON from AI");
          return reply({ success: true, model, data: parsed.data });
        }
        attempted.push(model + ": " + result.message);
        if (!result.retryable) break;
      }
      return fail(502, "Gemini request failed", attempted.join(" | "));
    } catch (error) {
      return fail(error.status || 500, error.message || "Internal server error");
    }
  }
};
