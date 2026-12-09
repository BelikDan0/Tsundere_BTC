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

export interface AiProviderOption {
  id: AiProviderId;
  displayName: string;
  defaultModels: string[];
  defaultBaseUrl: string;
  keyPlaceholder: string;
}

export const AI_PROVIDER_OPTIONS: AiProviderOption[] = [
  {
    id: 'gemini',
    displayName: 'Google Gemini (по умолчанию)',
    defaultModels: ['gemini-2.5-flash', 'gemini-2.5-pro', 'gemini-2.0-flash'],
    defaultBaseUrl: 'https://generativelanguage.googleapis.com/v1beta',
    keyPlaceholder: 'AIza… (или оставьте пустым для базового ключа)'
  },
  {
    id: 'openai',
    displayName: 'OpenAI (ChatGPT)',
    defaultModels: ['gpt-4o-mini', 'gpt-4o', 'o3-mini'],
    defaultBaseUrl: 'https://api.openai.com/v1',
    keyPlaceholder: 'sk-proj-…'
  },
  {
    id: 'deepseek',
    displayName: 'DeepSeek',
    defaultModels: ['deepseek-chat', 'deepseek-reasoner'],
    defaultBaseUrl: 'https://api.deepseek.com',
    keyPlaceholder: 'sk-…'
  },
  {
    id: 'anthropic',
    displayName: 'Anthropic (Claude)',
    defaultModels: ['claude-3-5-sonnet-latest', 'claude-3-5-haiku-latest'],
    defaultBaseUrl: 'https://api.anthropic.com/v1',
    keyPlaceholder: 'sk-ant-…'
  },
  {
    id: 'gigachat_custom',
    displayName: 'GigaChat / Свой OpenAI-совместимый API',
    defaultModels: ['GigaChat-Pro', 'GigaChat', 'google/gemini-2.5-flash', 'deepseek/deepseek-r1'],
    defaultBaseUrl: 'https://openrouter.ai/api/v1',
    keyPlaceholder: 'Bearer-токен или API-ключ прокси…'
  }
];

export interface AiRequestConfig {
  provider: AiProviderId;
  apiKey: string;
  model: string;
  customBaseUrl?: string;
}

export async function fetchProviderModels(config: AiRequestConfig): Promise<string[]> {
  const cleanKey = config.apiKey.trim();
  if (!cleanKey) {
    throw new Error('Сначала укажите API-ключ провайдера.');
  }

  if (config.provider === 'gemini') {
    const res = await fetch('https://generativelanguage.googleapis.com/v1beta/models', {
      headers: {
        'x-goog-api-key': cleanKey
      }
    });
    if (!res.ok) throw new Error(`Gemini HTTP ${res.status}`);
    const data = await res.json();
    const models: string[] = [];
    for (const item of data?.models || []) {
      const methods: string[] = item?.supportedGenerationMethods || [];
      if (methods.includes('generateContent') && typeof item?.name === 'string') {
        const shortName = item.name.replace(/^models\//, '');
        if (shortName.startsWith('gemini')) {
          models.push(shortName);
        }
      }
    }
    return models.length > 0 ? models : ['gemini-2.5-flash', 'gemini-2.5-pro'];
  }

  if (config.provider === 'anthropic') {
    return ['claude-3-5-sonnet-latest', 'claude-3-5-haiku-latest'];
  }

  const baseUrl =
    config.provider === 'openai'
      ? 'https://api.openai.com/v1'
      : config.provider === 'deepseek'
        ? 'https://api.deepseek.com'
        : (config.customBaseUrl || 'https://openrouter.ai/api/v1').replace(/\/+$/, '');

  const res = await fetch(`${baseUrl}/models`, {
    headers: {
      Authorization: `Bearer ${cleanKey}`
    }
  });
  if (!res.ok) throw new Error(`HTTP ${res.status}`);
  const data = await res.json();
  const list: string[] = (data?.data || [])
    .map((m: { id?: string }) => m?.id || '')
    .filter((id: string) => Boolean(id));
  return list;
}

export async function sendAiCompletion(
  config: AiRequestConfig,
  systemPrompt: string,
  messages: Array<{ role: 'user' | 'assistant'; content: string }>,
  jsonMode = false
): Promise<string> {
  const cleanKey = config.apiKey.trim();
  const cleanModel = config.model.trim();
  if (!cleanKey) {
    throw new Error('Не указан API-ключ или Bearer-токен для выбранного ИИ-провайдера.');
  }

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
    'Ты — помощник крипто-терминала Tsundere BTC.',
    [{ role: 'user', content: 'Ответь одним словом: ОК' }],
    false
  );
  if (!reply.trim()) throw new Error('Пустой ответ от модели');
  return { ok: true, latencyMs: Math.round(performance.now() - start) };
}
