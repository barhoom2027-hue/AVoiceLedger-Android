const CORS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type"
};

function reply(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: { ...CORS, "Content-Type": "application/json; charset=utf-8" }
  });
}

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") return new Response(null, { headers: CORS });
    if (request.method === "GET") return reply({ status: "ready", service: "VoiceLedger AI" });
    if (request.method !== "POST") return reply({ error: "Method not allowed" }, 405);
    if (!env.GEMINI_API_KEY) return reply({ error: "GEMINI_API_KEY is missing" }, 500);

    try {
      const body = await request.json();
      const transcript = String(body.transcript || "").trim();
      const customers = Array.isArray(body.customers) ? body.customers : [];
      if (!transcript) return reply({ error: "transcript is required" }, 400);
      if (transcript.length > 5000) return reply({ error: "Transcript too long" }, 413);

      const prompt = `أنت مساعد متخصص في فهم اللهجة اليمنية وتسجيل عمليات الديون. حلل النص التالي دون اختراع معلومات.
قائمة العملاء المعروفة: ${customers.join("، ")}
النص: "${transcript}"
أعد JSON فقط بهذه الحقول:
{
 "transcript": "النص كما ورد",
 "customerName": null,
 "amount": null,
 "currency": null,
 "direction": null,
 "paymentType": null,
 "description": null,
 "needsConfirmation": [],
 "confidence": "low"
}
direction يجب أن تكون "عليه" أو "له" أو null.
paymentType يجب أن تكون "نقداً" أو "آجل" أو null.
amount رقم فقط أو null.
إذا لم تكن المعلومة واضحة استخدم null وأضفها إلى needsConfirmation.
لا تعتبر ذكر اسم العميل أو المبلغ دليلاً على اتجاه الدين. لا تحفظ أي عملية.`;

      const response = await fetch(
        "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent",
        {
          method: "POST",
          headers: {
            "Content-Type": "application/json",
            "x-goog-api-key": env.GEMINI_API_KEY
          },
          body: JSON.stringify({
            contents: [{ role: "user", parts: [{ text: prompt }] }],
            generationConfig: {
              responseMimeType: "application/json",
              temperature: 0.1
            }
          })
        }
      );

      const result = await response.json();
      if (!response.ok) {
        return reply({
          error: "Gemini request failed",
          details: result.error?.message || "Unknown error"
        }, 502);
      }

      const output = result.candidates?.[0]?.content?.parts
        ?.map(part => part.text || "").join("").trim();
      if (!output) return reply({ error: "Empty AI response" }, 502);

      let data;
      try {
        data = JSON.parse(output);
      } catch {
        return reply({ error: "Invalid JSON from AI", output }, 502);
      }

      return reply({ success: true, data });
    } catch (error) {
      return reply({ error: "Processing failed", details: error.message }, 500);
    }
  }
};
