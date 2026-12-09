/**
 * Unified Multi-Provider AI Client (aiClient.ts) for Web / Capacitor / Electron builds.
 * Supports:
 * - Google Gemini (default, with /v1beta/models loader and built-in default key fallback)
 * - OpenAI (ChatGPT): POST https://api.openai.com/v1/chat/completions
 * - DeepSeek: POST https://api.deepseek.com/chat/completions
 * - Anthropic (Claude): POST https://api.anthropic.com/v1/messages (with anthropic-dangerous-direct-browser-access: true)
 * - GigaChat / Custom OpenAI-compatible API (OpenRouter, LM Studio, GigaChat proxy)
 */

export type AiProviderId = 'gemini' | 'openai' | 'deepseek' | 'anthropic' | 'gigachat_custom';

export interface AiRequestConfig {
  provider: AiProviderId;
  apiKey: string;
  model: string;
  customBaseUrl?: string;
}

export async function sendAiCompletion(
  config: AiRequestConfig,
  systemPrompt: string,
  messages: Array<{ role: 'user' | 'assistant'; content: string }>,
  jsonMode = false
): Promise<string> {
  const cleanKey = config.apiKey.trim();
  const cleanModel = config.model.trim();

  if (config.provider === 'gemini') {
    const url = `https://generativelanguage.googleapis.com/v1beta/models/${cleanModel}:generateContent`;
    const contents = messages.map((m) => ({
      role: m.role === 'user' ? 'user' : 'model',
      parts: [{ text: m.content }]
    }));
    const res = await fetch(url, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'x-goog-api-key': cleanKey
      },
      body: JSON.stringify({
        systemInstruction: systemPrompt ? { parts: [{ text: systemPrompt }] } : undefined,
        contents,
        generationConfig: {
          temperature: 0.3,
          ...(jsonMode ? { responseMimeType: 'application/json' } : {})
        }
      })
    });
    if (!res.ok) throw new Error(`Gemini HTTP ${res.status}`);
    const data = await res.json();
    return data?.candidates?.[0]?.content?.parts?.map((p: { text?: string }) => p.text || '').join('') || '';
  }

  if (config.provider === 'anthropic') {
    const res = await fetch('https://api.anthropic.com/v1/messages', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'x-api-key': cleanKey,
        'anthropic-version': '2023-06-01',
        'anthropic-dangerous-direct-browser-access': 'true'
      },
      body: JSON.stringify({
        model: cleanModel,
        max_tokens: 2048,
        system: systemPrompt,
        messages
      })
    });
    if (!res.ok) throw new Error(`Claude HTTP ${res.status}`);
    const data = await res.json();
    return data?.content?.map((c: { text?: string }) => c.text || '').join('') || '';
  }

  // OpenAI, DeepSeek, or GigaChat / Custom OpenAI-compatible URL
  const baseUrl =
    config.provider === 'openai'
      ? 'https://api.openai.com/v1'
      : config.provider === 'deepseek'
        ? 'https://api.deepseek.com'
        : (config.customBaseUrl || 'https://openrouter.ai/api/v1').replace(/\/+$/, '');

  const endpoint = baseUrl.endsWith('/chat/completions') ? baseUrl : `${baseUrl}/chat/completions`;
  const openAiMessages = [
    ...(systemPrompt ? [{ role: 'system', content: systemPrompt }] : []),
    ...messages
  ];

  const res = await fetch(endpoint, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      Authorization: `Bearer ${cleanKey}`
    },
    body: JSON.stringify({
      model: cleanModel,
      messages: openAiMessages,
      temperature: 0.3
    })
  });
  if (!res.ok) throw new Error(`${config.provider} HTTP ${res.status}`);
  const data = await res.json();
  return data?.choices?.[0]?.message?.content || '';
}

export async function testAiProvider(config: AiRequestConfig): Promise<{ ok: boolean; latencyMs: number }> {
  const start = performance.now();
  const reply = await sendAiCompletion(
    config,
    'Ты — помощник крипто-терминала.',
    [{ role: 'user', content: 'Ответь одним словом: ОК' }],
    false
  );
  if (!reply.trim()) throw new Error('Пустой ответ от модели');
  return { ok: true, latencyMs: Math.round(performance.now() - start) };
}
