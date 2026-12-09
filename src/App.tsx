import React, { useEffect, useMemo, useRef, useState } from 'react';
import { createChart, IChartApi, ISeriesApi, Time } from 'lightweight-charts';
import {
  Activity,
  Bell,
  BookOpen,
  Calculator,
  CheckCircle2,
  ExternalLink,
  HelpCircle,
  MessageSquare,
  RefreshCw,
  ShieldAlert,
  Sparkles,
  Upload,
  Volume2,
  VolumeX
} from 'lucide-react';
import {
  AI_PROVIDER_OPTIONS,
  AiProviderId,
  AiRequestConfig,
  fetchProviderModels,
  sendAiCompletion,
  testAiProvider
} from '../aiClient';

type TabId = 'chart' | 'radar' | 'ai' | 'risk' | 'guide';
type IntervalId = '1s' | '5s' | '10s' | '30s' | '1' | '5' | '15' | '60' | '240' | 'D' | 'W';

interface CandleBar {
  time: number;
  open: number;
  high: number;
  low: number;
  close: number;
}

interface OrderWall {
  price: number;
  sizeBtc: number;
  totalUsd: number;
}

interface RadarAlertEvent {
  id: string;
  timeStr: string;
  title: string;
  detail: string;
  isBull: boolean;
}

interface NewsItem {
  title: string;
  source: string;
  url: string;
}

interface ChatMsg {
  id: string;
  role: 'user' | 'assistant';
  text: string;
  timeStr: string;
}

const INTERVAL_LIST: Array<{ id: IntervalId; label: string; isSecond: boolean }> = [
  { id: '1s', label: '1с', isSecond: true },
  { id: '5s', label: '5с', isSecond: true },
  { id: '10s', label: '10с', isSecond: true },
  { id: '30s', label: '30с', isSecond: true },
  { id: '1', label: '1м', isSecond: false },
  { id: '5', label: '5м', isSecond: false },
  { id: '15', label: '15м', isSecond: false },
  { id: '60', label: '1ч', isSecond: false },
  { id: '240', label: '4ч', isSecond: false },
  { id: 'D', label: '1д', isSecond: false },
  { id: 'W', label: '1н', isSecond: false }
];

const LEVERAGE_TIERS = [5, 10, 20, 35, 50, 100];

export default function App() {
  const [activeTab, setActiveTab] = useState<TabId>('chart');
  const [customIconDataUrl, setCustomIconDataUrl] = useState<string>(
    () => localStorage.getItem('tsundere_custom_icon') || ''
  );
  const [customMascotDataUrl, setCustomMascotDataUrl] = useState<string>(
    () => localStorage.getItem('tsundere_custom_mascot') || ''
  );

  const iconSrc = customIconDataUrl || './icon.png';
  const mascotSrc = customMascotDataUrl || './mascot.png';

  // Live Bybit Telemetry
  const [lastPrice, setLastPrice] = useState<number>(0);
  const [prevPrice, setPrevPrice] = useState<number>(0);
  const [pct24h, setPct24h] = useState<number>(0);
  const [wsConnected, setWsConnected] = useState<boolean>(false);
  const [fngValue, setFngValue] = useState<string>('—');
  const [fngLabel, setFngLabel] = useState<string>('Загрузка…');

  // Chart State
  const [intervalId, setIntervalId] = useState<IntervalId>('5');
  const [chartType, setChartType] = useState<'candles' | 'line'>('candles');
  const [askWalls, setAskWalls] = useState<OrderWall[]>([]);
  const [bidWalls, setBidWalls] = useState<OrderWall[]>([]);
  const [longLiq5m, setLongLiq5m] = useState<number>(0);
  const [shortLiq5m, setShortLiq5m] = useState<number>(0);

  // Radar & Background Alarms
  const [soundEnabled, setSoundEnabled] = useState<boolean>(true);
  const [wakeLockEnabled, setWakeLockEnabled] = useState<boolean>(false);
  const [tr1mOn, setTr1mOn] = useState<boolean>(true);
  const [tr1mPct, setTr1mPct] = useState<string>('0.3');
  const [tr5mOn, setTr5mOn] = useState<boolean>(true);
  const [tr5mPct, setTr5mPct] = useState<string>('0.8');
  const [tr15mOn, setTr15mOn] = useState<boolean>(true);
  const [tr15mPct, setTr15mPct] = useState<string>('1.5');
  const [tgToken, setTgToken] = useState<string>(() => localStorage.getItem('tsundere_tg_token') || '');
  const [tgChatId, setTgChatId] = useState<string>(() => localStorage.getItem('tsundere_tg_chat') || '');
  const [tgStatus, setTgStatus] = useState<string>('');
  const [radarHistory, setRadarHistory] = useState<RadarAlertEvent[]>([]);

  // Multi-provider AI State
  const [aiProvider, setAiProvider] = useState<AiProviderId>(
    () => (localStorage.getItem('tsundere_ai_provider') as AiProviderId) || 'gemini'
  );
  const [aiKey, setAiKey] = useState<string>(() => localStorage.getItem('tsundere_ai_key') || '');
  const [aiModel, setAiModel] = useState<string>(
    () => localStorage.getItem('tsundere_ai_model') || 'gemini-2.5-flash'
  );
  const [customBaseUrl, setCustomBaseUrl] = useState<string>(
    () => localStorage.getItem('tsundere_ai_base_url') || 'https://openrouter.ai/api/v1'
  );
  const [availableModels, setAvailableModels] = useState<string[]>(
    AI_PROVIDER_OPTIONS[0].defaultModels
  );
  const [aiTestMsg, setAiTestMsg] = useState<string>('');
  const [aiAnalyzing, setAiAnalyzing] = useState<boolean>(false);
  const [aiAnalysisResult, setAiAnalysisResult] = useState<string>('');
  const [newsList, setNewsList] = useState<NewsItem[]>([]);
  const [chatInput, setChatInput] = useState<string>('');
  const [chatLoading, setChatLoading] = useState<boolean>(false);
  const [chatMessages, setChatMessages] = useState<ChatMsg[]>([]);

  // Risk & Leverage Tab
  const [depositUsd, setDepositUsd] = useState<string>('50');
  const [direction, setDirection] = useState<'LONG' | 'SHORT'>('LONG');
  const [entryPriceInput, setEntryPriceInput] = useState<string>('');
  const [targetPriceInput, setTargetPriceInput] = useState<string>('');

  // Guide Tab Checklist
  const [checks, setChecks] = useState<boolean[]>([false, false, false, false, false]);
  const [brandingStatus, setBrandingStatus] = useState<string>('');

  const chartContainerRef = useRef<HTMLDivElement | null>(null);
  const chartApiRef = useRef<IChartApi | null>(null);
  const candleSeriesRef = useRef<ISeriesApi<'Candlestick'> | null>(null);
  const lineSeriesRef = useRef<ISeriesApi<'Line'> | null>(null);
  const candlesBufferRef = useRef<CandleBar[]>([]);
  const priceHistoryRef = useRef<Array<{ ts: number; price: number }>>([]);
  const lastAlertTsRef = useRef<number>(0);

  // Sync window title with live BTC price
  useEffect(() => {
    if (lastPrice > 0) {
      const arrow = lastPrice >= prevPrice ? '▲' : '▼';
      document.title = `$${Math.round(lastPrice).toLocaleString('en-US')} ${arrow} Tsundere BTC`;
    } else {
      document.title = 'Tsundere BTC';
    }
  }, [lastPrice, prevPrice]);

  // Fetch Fear & Greed Index + Initial News
  useEffect(() => {
    fetch('https://api.alternative.me/fng/?limit=1')
      .then((r) => r.json())
      .then((d) => {
        const item = d?.data?.[0];
        if (item) {
          setFngValue(String(item.value));
          setFngLabel(String(item.value_classification || 'Neutral'));
        }
      })
      .catch(() => {});

    fetch('https://min-api.cryptocompare.com/data/v2/news/?lang=EN&categories=BTC')
      .then((r) => r.json())
      .then((d) => {
        const items: NewsItem[] = (d?.Data || []).slice(0, 12).map((n: Record<string, string>) => ({
          title: n.title || '',
          source: n.source || 'CryptoCompare',
          url: n.url || 'https://www.bybit.com'
        }));
        setNewsList(items);
      })
      .catch(() => {});
  }, []);

  // Load REST Klines from Bybit when standard timeframe selected
  useEffect(() => {
    const selectedObj = INTERVAL_LIST.find((x) => x.id === intervalId);
    if (!selectedObj || selectedObj.isSecond) {
      candlesBufferRef.current = [];
      return;
    }
    fetch(
      `https://api.bybit.com/v5/market/kline?category=linear&symbol=BTCUSDT&interval=${intervalId}&limit=300`
    )
      .then((r) => r.json())
      .then((d) => {
        const list: string[][] = d?.result?.list || [];
        const bars: CandleBar[] = list
          .map((row) => ({
            time: Math.floor(Number(row[0]) / 1000),
            open: Number(row[1]),
            high: Number(row[2]),
            low: Number(row[3]),
            close: Number(row[4])
          }))
          .reverse();
        candlesBufferRef.current = bars;
        if (bars.length > 0) {
          const latest = bars[bars.length - 1].close;
          setLastPrice((p) => (p === 0 ? latest : p));
        }
        renderBarsOnChart(bars);
      })
      .catch(() => {});
  }, [intervalId, chartType]);

  // Initialize lightweight-charts
  useEffect(() => {
    const el = chartContainerRef.current;
    if (!el) return;

    const chart = createChart(el, {
      width: el.clientWidth || 720,
      height: 410,
      layout: {
        background: { color: '#0B0E11' },
        textColor: '#848E9C'
      },
      grid: {
        vertLines: { color: '#1A2029' },
        horzLines: { color: '#1A2029' }
      },
      timeScale: {
        timeVisible: true,
        secondsVisible: true,
        borderColor: '#232A35'
      },
      rightPriceScale: {
        borderColor: '#232A35'
      }
    });

    const candleSeries = chart.addCandlestickSeries({
      upColor: '#0ECB81',
      downColor: '#F6465D',
      borderVisible: false,
      wickUpColor: '#0ECB81',
      wickDownColor: '#F6465D'
    });

    const lineSeries = chart.addLineSeries({
      color: '#F7A600',
      lineWidth: 2
    });

    chartApiRef.current = chart;
    candleSeriesRef.current = candleSeries;
    lineSeriesRef.current = lineSeries;

    const handleResize = () => {
      if (chartContainerRef.current && chartApiRef.current) {
        chartApiRef.current.applyOptions({ width: chartContainerRef.current.clientWidth });
      }
    };
    window.addEventListener('resize', handleResize);
    return () => {
      window.removeEventListener('resize', handleResize);
      chart.remove();
    };
  }, []);

  const renderBarsOnChart = (bars: CandleBar[]) => {
    if (!candleSeriesRef.current || !lineSeriesRef.current) return;
    if (chartType === 'candles') {
      lineSeriesRef.current.setData([]);
      candleSeriesRef.current.setData(
        bars.map((b) => ({
          time: b.time as Time,
          open: b.open,
          high: b.high,
          low: b.low,
          close: b.close
        }))
      );
    } else {
      candleSeriesRef.current.setData([]);
      lineSeriesRef.current.setData(
        bars.map((b) => ({
          time: b.time as Time,
          value: b.close
        }))
      );
    }
  };

  // Live Bybit WebSocket + Web Worker heartbeat
  useEffect(() => {
    let ws: WebSocket | null = null;
    let isDisposed = false;

    const workerCode = `
      setInterval(() => {
        postMessage('tick');
      }, 20000);
    `;
    const workerBlob = new Blob([workerCode], { type: 'application/javascript' });
    const workerUrl = URL.createObjectURL(workerBlob);
    const worker = new Worker(workerUrl);

    const connect = () => {
      if (isDisposed) return;
      ws = new WebSocket('wss://stream.bybit.com/v5/public/linear');
      ws.onopen = () => {
        setWsConnected(true);
        ws?.send(
          JSON.stringify({
            op: 'subscribe',
            args: [
              'publicTrade.BTCUSDT',
              'tickers.BTCUSDT',
              'orderbook.50.BTCUSDT',
              'allLiquidation.BTCUSDT'
            ]
          })
        );
      };
      ws.onmessage = (ev) => {
        try {
          const msg = JSON.parse(ev.data);
          if (msg.topic === 'tickers.BTCUSDT' && msg.data) {
            const p = Number(msg.data.lastPrice);
            if (p > 0) {
              setLastPrice((old) => {
                if (old > 0) setPrevPrice(old);
                return p;
              });
            }
            if (msg.data.price24hPcnt !== undefined) {
              setPct24h(Number(msg.data.price24hPcnt) * 100);
            }
          } else if (msg.topic === 'publicTrade.BTCUSDT' && Array.isArray(msg.data)) {
            const trade = msg.data[msg.data.length - 1];
            const price = Number(trade?.p);
            const tsSec = Math.floor(Number(trade?.T || Date.now()) / 1000);
            if (price > 0) {
              setLastPrice((old) => {
                if (old > 0) setPrevPrice(old);
                return price;
              });
              updateLiveCandle(price, tsSec);
              checkRadarThresholds(price, Date.now());
            }
          } else if (msg.topic === 'orderbook.50.BTCUSDT' && msg.data) {
            const asks: string[][] = msg.data.a || [];
            const bids: string[][] = msg.data.b || [];
            if (asks.length > 0) {
              const parsedAsks = asks
                .map((r) => ({
                  price: Number(r[0]),
                  sizeBtc: Number(r[1]),
                  totalUsd: Number(r[0]) * Number(r[1])
                }))
                .filter((r) => r.sizeBtc > 0)
                .sort((a, b) => b.sizeBtc - a.sizeBtc)
                .slice(0, 3);
              if (parsedAsks.length > 0) setAskWalls(parsedAsks);
            }
            if (bids.length > 0) {
              const parsedBids = bids
                .map((r) => ({
                  price: Number(r[0]),
                  sizeBtc: Number(r[1]),
                  totalUsd: Number(r[0]) * Number(r[1])
                }))
                .filter((r) => r.sizeBtc > 0)
                .sort((a, b) => b.sizeBtc - a.sizeBtc)
                .slice(0, 3);
              if (parsedBids.length > 0) setBidWalls(parsedBids);
            }
          } else if (msg.topic === 'allLiquidation.BTCUSDT' && Array.isArray(msg.data)) {
            for (const liq of msg.data) {
              const usd = Number(liq.p) * Number(liq.v);
              if (liq.S === 'Buy') {
                setLongLiq5m((v) => v + usd);
              } else {
                setShortLiq5m((v) => v + usd);
              }
            }
          }
        } catch {
          // ignore malformed packet
        }
      };
      ws.onclose = () => {
        setWsConnected(false);
        if (!isDisposed) setTimeout(connect, 2500);
      };
    };

    connect();
    worker.onmessage = () => {
      if (ws && ws.readyState === WebSocket.OPEN) {
        ws.send(JSON.stringify({ op: 'ping' }));
      }
    };

    return () => {
      isDisposed = true;
      worker.terminate();
      URL.revokeObjectURL(workerUrl);
      ws?.close();
    };
  }, []);

  const updateLiveCandle = (price: number, tsSec: number) => {
    const bars = candlesBufferRef.current;
    const bucketSec =
      intervalId === '1s'
        ? 1
        : intervalId === '5s'
          ? 5
          : intervalId === '10s'
            ? 10
            : intervalId === '30s'
              ? 30
              : 60;
    const bucketTime = Math.floor(tsSec / bucketSec) * bucketSec;

    if (bars.length === 0 || bars[bars.length - 1].time < bucketTime) {
      const nextBar: CandleBar = {
        time: bucketTime,
        open: price,
        high: price,
        low: price,
        close: price
      };
      candlesBufferRef.current = [...bars.slice(-299), nextBar];
    } else {
      const last = bars[bars.length - 1];
      last.high = Math.max(last.high, price);
      last.low = Math.min(last.low, price);
      last.close = price;
    }
    renderBarsOnChart(candlesBufferRef.current);
  };

  const playAlertSiren = (isBull: boolean) => {
    if (!soundEnabled) return;
    try {
      const AudioCtx = window.AudioContext || (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext;
      const ctx = new AudioCtx();
      const osc = ctx.createOscillator();
      const gain = ctx.createGain();
      osc.type = 'sawtooth';
      osc.frequency.setValueAtTime(isBull ? 540 : 440, ctx.currentTime);
      osc.frequency.linearRampToValueAtTime(isBull ? 880 : 260, ctx.currentTime + 0.35);
      gain.gain.setValueAtTime(0.15, ctx.currentTime);
      gain.gain.exponentialRampToValueAtTime(0.001, ctx.currentTime + 0.4);
      osc.connect(gain);
      gain.connect(ctx.destination);
      osc.start();
      osc.stop(ctx.currentTime + 0.4);
    } catch {
      // ignore audio context block
    }
  };

  const triggerSystemNotification = (title: string, body: string) => {
    if ('Notification' in window && Notification.permission === 'granted') {
      new Notification(title, {
        body,
        icon: iconSrc
      });
    }
    if (tgToken.trim() && tgChatId.trim()) {
      fetch(`https://api.telegram.org/bot${tgToken.trim()}/sendMessage`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          chat_id: tgChatId.trim(),
          text: `⚡ Tsundere BTC: ${title}\n${body}`
        })
      }).catch(() => {});
    }
  };

  const checkRadarThresholds = (price: number, nowMs: number) => {
    const hist = priceHistoryRef.current;
    hist.push({ ts: nowMs, price });
    const cutoff = nowMs - 15 * 60 * 1000;
    while (hist.length > 0 && hist[0].ts < cutoff) {
      hist.shift();
    }
    if (nowMs - lastAlertTsRef.current < 25000) return;

    const findOldPrice = (msAgo: number) => {
      const target = nowMs - msAgo;
      const found = hist.find((x) => x.ts >= target);
      return found ? found.price : price;
    };

    const p1m = findOldPrice(60_000);
    const chg1m = ((price - p1m) / p1m) * 100;
    if (tr1mOn && Math.abs(chg1m) >= ( parseFloat(tr1mPct) || 0.3 )) {
      lastAlertTsRef.current = nowMs;
      const isBull = chg1m > 0;
      const title = isBull ? 'Быстрый импульс ВВЕРХ (1м)' : 'Быстрый пролив ВНИЗ (1м)';
      const detail = `Изменение ${chg1m >= 0 ? '+' : ''}${chg1m.toFixed(2)}% · Цена $${price.toLocaleString('en-US')}`;
      setRadarHistory((prev) => [
        { id: String(nowMs), timeStr: new Date().toLocaleTimeString(), title, detail, isBull },
        ...prev.slice(0, 29)
      ]);
      playAlertSiren(isBull);
      triggerSystemNotification(title, detail);
    }
  };

  // Screen Wake Lock
  const toggleWakeLock = async () => {
    const next = !wakeLockEnabled;
    setWakeLockEnabled(next);
    if (next && 'wakeLock' in navigator) {
      try {
        await (navigator as unknown as { wakeLock: { request: (t: string) => Promise<unknown> } }).wakeLock.request('screen');
      } catch {
        // ignore if unsupported
      }
    }
  };

  // Custom Icon / Mascot Upload via FileReader -> localStorage
  const handleCustomImageUpload = (
    e: React.ChangeEvent<HTMLInputElement>,
    target: 'icon' | 'mascot'
  ) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = () => {
      const dataUrl = typeof reader.result === 'string' ? reader.result : '';
      if (!dataUrl) return;
      if (target === 'icon') {
        localStorage.setItem('tsundere_custom_icon', dataUrl);
        setCustomIconDataUrl(dataUrl);
        setBrandingStatus('Своя иконка (icon.png) сохранена в localStorage и сразу применена!');
      } else {
        localStorage.setItem('tsundere_custom_mascot', dataUrl);
        setCustomMascotDataUrl(dataUrl);
        setBrandingStatus('Свой маскот (mascot.png) сохранён в localStorage и сразу применён!');
      }
    };
    reader.readAsDataURL(file);
  };

  const currentAiConfig = (): AiRequestConfig => ({
    provider: aiProvider,
    apiKey: aiKey,
    model: aiModel,
    customBaseUrl
  });

  const handleLoadModels = async () => {
    try {
      setAiTestMsg('Загружаем список моделей…');
      const models = await fetchProviderModels(currentAiConfig());
      setAvailableModels(models);
      if (models.length > 0 && !models.includes(aiModel)) {
        setAiModel(models[0]);
      }
      setAiTestMsg(`Загружено моделей: ${models.length}`);
    } catch (err) {
      setAiTestMsg(`Ошибка загрузки моделей: ${(err as Error).message}`);
    }
  };

  const handleTestAi = async () => {
    try {
      setAiTestMsg('Проверка выбранного ИИ…');
      const res = await testAiProvider(currentAiConfig());
      setAiTestMsg(`ОК! Ответ получен за ${res.latencyMs} мс`);
    } catch (err) {
      setAiTestMsg(`Ошибка: ${(err as Error).message}`);
    }
  };

  const handleRunDeepAnalysis = async () => {
    try {
      setAiAnalyzing(true);
      setAiAnalysisResult('');
      const newsText = newsList
        .slice(0, 10)
        .map((n, i) => `${i + 1}. [${n.source}] ${n.title}`)
        .join('\n');
      const prompt = `Текущая цена BTCUSDT на Bybit: $${lastPrice || 97000} (${pct24h.toFixed(2)}% за 24ч).
Индекс страха и жадности: ${fngValue} (${fngLabel}).
Ликвидации за 5м: Лонги $${Math.round(longLiq5m)}, Шорты $${Math.round(shortLiq5m)}.
Свежие новости:
${newsText}

Сделай глубокий разбор рынка простым русским языком по 4 блокам:
1. Картина по таймфреймам (5м, 1ч, 4ч).
2. Стены в стакане, деньги и ликвидации.
3. Важные новости против информационного шума.
4. Два конкретных сценария (Вверх и Вниз) + рекомендация по плечу и риску.`;
      const reply = await sendAiCompletion(
        currentAiConfig(),
        'Ты — опытный крипто-аналитик терминала Tsundere BTC на бирже Bybit.',
        [{ role: 'user', content: prompt }],
        false
      );
      setAiAnalysisResult(reply);
    } catch (err) {
      setAiAnalysisResult(`Ошибка ИИ-анализа: ${(err as Error).message}`);
    } finally {
      setAiAnalyzing(false);
    }
  };

  const handleSendChat = async (questionText: string) => {
    const q = questionText.trim();
    if (!q || chatLoading) return;
    const userMsg: ChatMsg = {
      id: String(Date.now()),
      role: 'user',
      text: q,
      timeStr: new Date().toLocaleTimeString()
    };
    setChatMessages((prev) => [...prev, userMsg]);
    setChatInput('');
    setChatLoading(true);
    try {
      const reply = await sendAiCompletion(
        currentAiConfig(),
        `Ты — ИИ-аналитик Tsundere BTC. Живая цена BTCUSDT на Bybit: $${lastPrice || 97000} (${pct24h.toFixed(2)}%). Отвечай кратко, по делу и на русском языке.`,
        [
          ...chatMessages.map((m) => ({ role: m.role, content: m.text })),
          { role: 'user', content: q }
        ],
        false
      );
      setChatMessages((prev) => [
        ...prev,
        {
          id: String(Date.now() + 1),
          role: 'assistant',
          text: reply,
          timeStr: new Date().toLocaleTimeString()
        }
      ]);
    } catch (err) {
      setChatMessages((prev) => [
        ...prev,
        {
          id: String(Date.now() + 1),
          role: 'assistant',
          text: `Ошибка: ${(err as Error).message}`,
          timeStr: new Date().toLocaleTimeString()
        }
      ]);
    } finally {
      setChatLoading(false);
    }
  };

  // Leverage comparison table calculation
  const leverageRows = useMemo(() => {
    const dep = Math.max(1, parseFloat(depositUsd) || 50);
    const entry = parseFloat(entryPriceInput) || (lastPrice > 0 ? lastPrice : 97000);
    const defaultTarget = direction === 'LONG' ? entry * 1.015 : entry * 0.985;
    const target = parseFloat(targetPriceInput) || defaultTarget;
    const mmr = 0.004;

    return LEVERAGE_TIERS.map((lev) => {
      const posUsd = dep * lev;
      const marketFee = posUsd * 0.0011;
      const limitFee = posUsd * 0.0004;
      const liqPrice =
        direction === 'LONG'
          ? entry * (1 - 1 / lev + mmr)
          : entry * (1 + 1 / lev - mmr);
      const distPct = Math.abs((liqPrice - entry) / entry) * 100;
      const moveRatio =
        direction === 'LONG' ? (target - entry) / entry : (entry - target) / entry;
      const netProfitUsd = posUsd * moveRatio - marketFee;
      const netProfitPct = (netProfitUsd / dep) * 100;
      return {
        lev,
        posUsd,
        marketFee,
        limitFee,
        liqPrice,
        distPct,
        netProfitUsd,
        netProfitPct,
        isDanger: distPct < 1.0
      };
    });
  }, [depositUsd, direction, entryPriceInput, targetPriceInput, lastPrice]);

  return (
    <div style={{ minHeight: '100vh', backgroundColor: '#0B0E11', color: '#EAECEF', fontFamily: 'system-ui, -apple-system, sans-serif' }}>
      {/* Sticky Top Header */}
      <header
        style={{
          position: 'sticky',
          top: 0,
          zIndex: 40,
          backgroundColor: '#14181F',
          borderBottom: '1px solid #232A35',
          padding: '8px 14px',
          display: 'flex',
          flexWrap: 'wrap',
          alignItems: 'center',
          justifyContent: 'space-between',
          gap: '10px'
        }}
      >
        <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
          <img
            src={iconSrc}
            alt="Tsundere BTC"
            style={{
              width: 38,
              height: 38,
              borderRadius: '50%',
              objectFit: 'cover',
              border: '1.5px solid #F7A600'
            }}
          />
          <div>
            <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
              <span style={{ fontWeight: 800, fontSize: 16, color: '#F7A600' }}>Tsundere BTC</span>
              <span
                style={{
                  fontFamily: 'monospace',
                  fontWeight: 800,
                  fontSize: 22,
                  color: lastPrice >= prevPrice ? '#0ECB81' : '#F6465D'
                }}
              >
                {lastPrice > 0 ? `$${lastPrice.toLocaleString('en-US', { minimumFractionDigits: 1, maximumFractionDigits: 1 })}` : 'Подключение…'}
              </span>
              <span
                style={{
                  fontSize: 13,
                  fontWeight: 700,
                  padding: '2px 6px',
                  borderRadius: 5,
                  backgroundColor: pct24h >= 0 ? 'rgba(14,203,129,0.15)' : 'rgba(246,70,93,0.15)',
                  color: pct24h >= 0 ? '#0ECB81' : '#F6465D'
                }}
              >
                {pct24h >= 0 ? '+' : ''}
                {pct24h.toFixed(2)}%
              </span>
            </div>
            <div style={{ fontSize: 12, color: '#848E9C', display: 'flex', alignItems: 'center', gap: 8 }}>
              <span style={{ display: 'inline-flex', alignItems: 'center', gap: 4 }}>
                <span
                  style={{
                    width: 8,
                    height: 8,
                    borderRadius: '50%',
                    backgroundColor: wsConnected ? '#0ECB81' : '#F6465D'
                  }}
                />
                {wsConnected ? 'Bybit Онлайн' : 'Переподключение…'}
              </span>
              <span>· Страх и Жадность: {fngValue} ({fngLabel})</span>
            </div>
          </div>
        </div>

        <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
          <button
            onClick={() => setActiveTab('guide')}
            style={{
              height: 38,
              padding: '0 12px',
              borderRadius: 8,
              border: '1px solid #232A35',
              backgroundColor: activeTab === 'guide' ? 'rgba(247,166,0,0.18)' : '#0B0E11',
              color: '#F7A600',
              fontWeight: 700,
              cursor: 'pointer'
            }}
          >
            ? Гайд
          </button>
          <a
            href="https://www.bybit.com/trade/usdt/BTCUSDT"
            target="_blank"
            rel="noreferrer"
            style={{
              height: 38,
              padding: '0 14px',
              borderRadius: 8,
              backgroundColor: '#F7A600',
              color: '#0B0E11',
              fontWeight: 800,
              textDecoration: 'none',
              display: 'inline-flex',
              alignItems: 'center',
              gap: 6
            }}
          >
            Торговать на Bybit <ExternalLink size={15} />
          </a>
        </div>
      </header>

      {/* Navigation Tabs */}
      <nav
        style={{
          display: 'flex',
          backgroundColor: '#14181F',
          borderBottom: '1px solid #232A35',
          overflowX: 'auto'
        }}
      >
        {[
          { id: 'chart', label: 'График', icon: <Activity size={16} /> },
          { id: 'radar', label: 'Радар и тревоги', icon: <Bell size={16} /> },
          { id: 'ai', label: 'Новости и ИИ', icon: <Sparkles size={16} /> },
          { id: 'risk', label: 'Плечи и риск', icon: <Calculator size={16} /> },
          { id: 'guide', label: 'Гайд', icon: <HelpCircle size={16} /> }
        ].map((tab) => {
          const active = activeTab === tab.id;
          return (
            <button
              key={tab.id}
              onClick={() => setActiveTab(tab.id as TabId)}
              style={{
                flex: 1,
                minHeight: 44,
                padding: '0 14px',
                backgroundColor: 'transparent',
                border: 'none',
                borderBottom: active ? '2px solid #F7A600' : '2px solid transparent',
                color: active ? '#F7A600' : '#848E9C',
                fontWeight: active ? 700 : 500,
                fontSize: 15,
                display: 'inline-flex',
                alignItems: 'center',
                justifyContent: 'center',
                gap: 6,
                cursor: 'pointer',
                whiteSpace: 'nowrap'
              }}
            >
              {tab.icon} {tab.label}
            </button>
          );
        })}
      </nav>

      {/* Tab Content */}
      <main style={{ padding: 14, maxWidth: 1400, margin: '0 auto' }}>
        <div style={{ display: activeTab === 'chart' ? 'block' : 'none' }}>
          <div
            style={{
              backgroundColor: '#14181F',
              border: '1px solid #232A35',
              borderRadius: 10,
              padding: 12,
              marginBottom: 12
            }}
          >
            <div style={{ display: 'flex', flexWrap: 'wrap', justifyContent: 'space-between', gap: 8, marginBottom: 10 }}>
              <div style={{ display: 'flex', flexWrap: 'wrap', gap: 5 }}>
                {INTERVAL_LIST.map((tf) => (
                  <button
                    key={tf.id}
                    onClick={() => setIntervalId(tf.id)}
                    style={{
                      padding: '6px 10px',
                      borderRadius: 6,
                      border: intervalId === tf.id ? '1px solid #F7A600' : '1px solid #232A35',
                      backgroundColor: intervalId === tf.id ? 'rgba(247,166,0,0.18)' : '#0B0E11',
                      color: intervalId === tf.id ? '#F7A600' : '#EAECEF',
                      fontWeight: 700,
                      cursor: 'pointer'
                    }}
                  >
                    {tf.label}
                  </button>
                ))}
              </div>
              <div style={{ display: 'flex', gap: 6 }}>
                <button
                  onClick={() => setChartType('candles')}
                  style={{
                    padding: '6px 12px',
                    borderRadius: 6,
                    border: '1px solid #232A35',
                    backgroundColor: chartType === 'candles' ? '#F7A600' : '#0B0E11',
                    color: chartType === 'candles' ? '#0B0E11' : '#EAECEF',
                    fontWeight: 700,
                    cursor: 'pointer'
                  }}
                >
                  Свечи
                </button>
                <button
                  onClick={() => setChartType('line')}
                  style={{
                    padding: '6px 12px',
                    borderRadius: 6,
                    border: '1px solid #232A35',
                    backgroundColor: chartType === 'line' ? '#F7A600' : '#0B0E11',
                    color: chartType === 'line' ? '#0B0E11' : '#EAECEF',
                    fontWeight: 700,
                    cursor: 'pointer'
                  }}
                >
                  Линия
                </button>
              </div>
            </div>
            <div ref={chartContainerRef} style={{ width: '100%', height: 410 }} />
          </div>

          {/* Orderbook Walls & Liquidations */}
          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(290px, 1fr))', gap: 12 }}>
            <div style={{ backgroundColor: '#14181F', border: '1px solid #232A35', borderRadius: 10, padding: 14 }}>
              <h3 style={{ margin: '0 0 10px 0', fontSize: 16, color: '#F7A600' }}>Стены в стакане Bybit</h3>
              <div style={{ fontSize: 13, color: '#F6465D', marginBottom: 4 }}>Крупные продажи сверху (сопротивление):</div>
              {askWalls.map((w, i) => (
                <div key={i} style={{ display: 'flex', justifyContent: 'space-between', fontFamily: 'monospace', fontSize: 14, padding: '3px 0' }}>
                  <span>${w.price.toLocaleString('en-US')}</span>
                  <span>{w.sizeBtc.toFixed(2)} BTC (${Math.round(w.totalUsd).toLocaleString('en-US')})</span>
                </div>
              ))}
              <div style={{ fontSize: 13, color: '#0ECB81', margin: '10px 0 4px 0' }}>Крупные покупки снизу (поддержка):</div>
              {bidWalls.map((w, i) => (
                <div key={i} style={{ display: 'flex', justifyContent: 'space-between', fontFamily: 'monospace', fontSize: 14, padding: '3px 0' }}>
                  <span>${w.price.toLocaleString('en-US')}</span>
                  <span>{w.sizeBtc.toFixed(2)} BTC (${Math.round(w.totalUsd).toLocaleString('en-US')})</span>
                </div>
              ))}
            </div>

            <div style={{ backgroundColor: '#14181F', border: '1px solid #232A35', borderRadius: 10, padding: 14 }}>
              <h3 style={{ margin: '0 0 10px 0', fontSize: 16, color: '#F7A600' }}>Кого сейчас выбивает (ликвидации)</h3>
              <div style={{ display: 'flex', justifyContent: 'space-between', marginBottom: 8 }}>
                <span>Выбило лонгов (ставки вверх):</span>
                <strong style={{ color: '#F6465D', fontFamily: 'monospace' }}>${Math.round(longLiq5m).toLocaleString('en-US')}</strong>
              </div>
              <div style={{ display: 'flex', justifyContent: 'space-between' }}>
                <span>Выбило шортов (ставки вниз):</span>
                <strong style={{ color: '#0ECB81', fontFamily: 'monospace' }}>${Math.round(shortLiq5m).toLocaleString('en-US')}</strong>
              </div>
            </div>
          </div>
        </div>

        {/* RADAR TAB */}
        {activeTab === 'radar' && (
          <div style={{ display: 'grid', gap: 14 }}>
            <div style={{ backgroundColor: '#14181F', border: '1px solid #232A35', borderRadius: 10, padding: 16 }}>
              <h2 style={{ margin: '0 0 12px 0', fontSize: 18, color: '#F7A600' }}>Радар резких движений и фоновые тревоги</h2>
              <div style={{ display: 'flex', flexWrap: 'wrap', gap: 10, marginBottom: 14 }}>
                <button
                  onClick={() => setSoundEnabled(!soundEnabled)}
                  style={{
                    minHeight: 42,
                    padding: '0 14px',
                    borderRadius: 8,
                    border: '1px solid #232A35',
                    backgroundColor: soundEnabled ? 'rgba(14,203,129,0.18)' : '#0B0E11',
                    color: soundEnabled ? '#0ECB81' : '#848E9C',
                    fontWeight: 700,
                    display: 'inline-flex',
                    alignItems: 'center',
                    gap: 6,
                    cursor: 'pointer'
                  }}
                >
                  {soundEnabled ? <Volume2 size={16} /> : <VolumeX size={16} />}
                  {soundEnabled ? 'Звук сирены: ВКЛ' : 'Звук сирены: ВЫКЛ'}
                </button>

                <button
                  onClick={() => playAlertSiren(true)}
                  style={{
                    minHeight: 42,
                    padding: '0 14px',
                    borderRadius: 8,
                    border: '1px solid #F7A600',
                    backgroundColor: '#0B0E11',
                    color: '#F7A600',
                    fontWeight: 700,
                    cursor: 'pointer'
                  }}
                >
                  Тест звука
                </button>

                <button
                  onClick={async () => {
                    if ('Notification' in window) {
                      const p = await Notification.requestPermission();
                      if (p === 'granted') {
                        triggerSystemNotification('Tsundere BTC · Тест пуша', 'Уведомления с иконкой ./icon.png работают!');
                      }
                    }
                  }}
                  style={{
                    minHeight: 42,
                    padding: '0 14px',
                    borderRadius: 8,
                    border: '1px solid #F7A600',
                    backgroundColor: '#F7A600',
                    color: '#0B0E11',
                    fontWeight: 800,
                    cursor: 'pointer'
                  }}
                >
                  Разрешить и проверить пуш (с ./icon.png)
                </button>

                <button
                  onClick={toggleWakeLock}
                  style={{
                    minHeight: 42,
                    padding: '0 14px',
                    borderRadius: 8,
                    border: '1px solid #232A35',
                    backgroundColor: wakeLockEnabled ? 'rgba(247,166,0,0.18)' : '#0B0E11',
                    color: wakeLockEnabled ? '#F7A600' : '#EAECEF',
                    fontWeight: 700,
                    cursor: 'pointer'
                  }}
                >
                  Не гасить экран (Wake Lock): {wakeLockEnabled ? 'ВКЛ' : 'ВЫКЛ'}
                </button>
              </div>

              <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(240px, 1fr))', gap: 10 }}>
                <div style={{ backgroundColor: '#0B0E11', border: '1px solid #232A35', borderRadius: 8, padding: 12 }}>
                  <label style={{ display: 'flex', justifyContent: 'space-between', fontWeight: 700, marginBottom: 8 }}>
                    <span>Быстрый импульс (1 мин)</span>
                    <input type="checkbox" checked={tr1mOn} onChange={(e) => setTr1mOn(e.target.checked)} />
                  </label>
                  <input
                    value={tr1mPct}
                    onChange={(e) => setTr1mPct(e.target.value)}
                    style={{ width: '100%', height: 38, backgroundColor: '#14181F', border: '1px solid #232A35', borderRadius: 6, color: '#EAECEF', padding: '0 10px' }}
                  />
                </div>
                <div style={{ backgroundColor: '#0B0E11', border: '1px solid #232A35', borderRadius: 8, padding: 12 }}>
                  <label style={{ display: 'flex', justifyContent: 'space-between', fontWeight: 700, marginBottom: 8 }}>
                    <span>Новостной рывок (5 мин, %)</span>
                    <input type="checkbox" checked={tr5mOn} onChange={(e) => setTr5mOn(e.target.checked)} />
                  </label>
                  <input
                    value={tr5mPct}
                    onChange={(e) => setTr5mPct(e.target.value)}
                    style={{ width: '100%', height: 38, backgroundColor: '#14181F', border: '1px solid #232A35', borderRadius: 6, color: '#EAECEF', padding: '0 10px' }}
                  />
                </div>
                <div style={{ backgroundColor: '#0B0E11', border: '1px solid #232A35', borderRadius: 8, padding: 12 }}>
                  <label style={{ display: 'flex', justifyContent: 'space-between', fontWeight: 700, marginBottom: 8 }}>
                    <span>Сильный пролив/памп (15м, %)</span>
                    <input type="checkbox" checked={tr15mOn} onChange={(e) => setTr15mOn(e.target.checked)} />
                  </label>
                  <input
                    value={tr15mPct}
                    onChange={(e) => setTr15mPct(e.target.value)}
                    style={{ width: '100%', height: 38, backgroundColor: '#14181F', border: '1px solid #232A35', borderRadius: 6, color: '#EAECEF', padding: '0 10px' }}
                  />
                </div>
              </div>
            </div>

            {/* Telegram Alert Forwarding */}
            <div style={{ backgroundColor: '#14181F', border: '1px solid #232A35', borderRadius: 10, padding: 16 }}>
              <h3 style={{ margin: '0 0 10px 0', fontSize: 16, color: '#F7A600' }}>Дублировать тревоги в Telegram</h3>
              <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))', gap: 10, marginBottom: 10 }}>
                <input
                  placeholder="Bot Token (123456:AAH...)"
                  value={tgToken}
                  onChange={(e) => {
                    setTgToken(e.target.value);
                    localStorage.setItem('tsundere_tg_token', e.target.value);
                  }}
                  style={{ height: 42, backgroundColor: '#0B0E11', border: '1px solid #232A35', borderRadius: 8, color: '#EAECEF', padding: '0 12px' }}
                />
                <input
                  placeholder="Chat ID (123456789)"
                  value={tgChatId}
                  onChange={(e) => {
                    setTgChatId(e.target.value);
                    localStorage.setItem('tsundere_tg_chat', e.target.value);
                  }}
                  style={{ height: 42, backgroundColor: '#0B0E11', border: '1px solid #232A35', borderRadius: 8, color: '#EAECEF', padding: '0 12px' }}
                />
                <button
                  onClick={async () => {
                    setTgStatus('Отправка…');
                    try {
                      const r = await fetch(`https://api.telegram.org/bot${tgToken.trim()}/sendMessage`, {
                        method: 'POST',
                        headers: { 'Content-Type': 'application/json' },
                        body: JSON.stringify({
                          chat_id: tgChatId.trim(),
                          text: `✅ Tsundere BTC подключён! Текущая цена BTC: $${lastPrice || 97000}`
                        })
                      });
                      setTgStatus(r.ok ? 'Успешно отправлено в Telegram!' : `Ошибка HTTP ${r.status}`);
                    } catch (err) {
                      setTgStatus(`Ошибка: ${(err as Error).message}`);
                    }
                  }}
                  style={{ height: 42, backgroundColor: '#F7A600', color: '#0B0E11', fontWeight: 800, border: 'none', borderRadius: 8, cursor: 'pointer' }}
                >
                  Тест в Telegram
                </button>
              </div>
              {tgStatus && <div style={{ fontSize: 13, color: '#0ECB81' }}>{tgStatus}</div>}
            </div>

            {/* Alert History */}
            <div style={{ backgroundColor: '#14181F', border: '1px solid #232A35', borderRadius: 10, padding: 16 }}>
              <h3 style={{ margin: '0 0 10px 0', fontSize: 16 }}>Журнал срабатываний радара</h3>
              {radarHistory.length === 0 ? (
                <div style={{ color: '#848E9C', fontSize: 14 }}>Пока тревог не было. Радар следит за ценой каждую секунду.</div>
              ) : (
                radarHistory.map((item) => (
                  <div key={item.id} style={{ padding: '8px 0', borderBottom: '1px solid #232A35', display: 'flex', justifyContent: 'space-between' }}>
                    <div>
                      <strong style={{ color: item.isBull ? '#0ECB81' : '#F6465D' }}>{item.title}</strong>
                      <div style={{ fontSize: 13, color: '#848E9C' }}>{item.detail}</div>
                    </div>
                    <span style={{ fontFamily: 'monospace', fontSize: 12, color: '#848E9C' }}>{item.timeStr}</span>
                  </div>
                ))
              )}
            </div>
          </div>
        )}

        {/* NEWS & AI TAB (WITH ./mascot.png AVATAR) */}
        {activeTab === 'ai' && (
          <div style={{ display: 'grid', gap: 14 }}>
            <div style={{ backgroundColor: '#14181F', border: '1px solid #232A35', borderRadius: 10, padding: 16 }}>
              <div style={{ display: 'flex', alignItems: 'center', gap: 12, marginBottom: 14 }}>
                <img
                  src={mascotSrc}
                  alt="Tsundere BTC Mascot"
                  style={{ width: 54, height: 54, borderRadius: 12, objectFit: 'cover', border: '1.5px solid #F7A600' }}
                />
                <div>
                  <h2 style={{ margin: 0, fontSize: 18, color: '#F7A600' }}>Tsundere BTC · ИИ-аналитик и новости</h2>
                  <div style={{ fontSize: 13, color: '#848E9C' }}>Поддержка Gemini, OpenAI (ChatGPT), DeepSeek, Claude и GigaChat / OpenRouter</div>
                </div>
              </div>

              {/* Multi-provider settings */}
              <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))', gap: 10, marginBottom: 12 }}>
                <div>
                  <div style={{ fontSize: 13, color: '#848E9C', marginBottom: 4 }}>ИИ-провайдер</div>
                  <select
                    value={aiProvider}
                    onChange={(e) => {
                      const next = e.target.value as AiProviderId;
                      setAiProvider(next);
                      localStorage.setItem('tsundere_ai_provider', next);
                      const opt = AI_PROVIDER_OPTIONS.find((x) => x.id === next);
                      if (opt) {
                        setAvailableModels(opt.defaultModels);
                        setAiModel(opt.defaultModels[0]);
                      }
                    }}
                    style={{ width: '100%', height: 42, backgroundColor: '#0B0E11', border: '1px solid #232A35', borderRadius: 8, color: '#EAECEF', padding: '0 10px' }}
                  >
                    {AI_PROVIDER_OPTIONS.map((p) => (
                      <option key={p.id} value={p.id}>
                        {p.displayName}
                      </option>
                    ))}
                  </select>
                </div>

                <div>
                  <div style={{ fontSize: 13, color: '#848E9C', marginBottom: 4 }}>API-ключ / Bearer-токен</div>
                  <input
                    type="password"
                    placeholder="AIza... / sk-..."
                    value={aiKey}
                    onChange={(e) => {
                      setAiKey(e.target.value);
                      localStorage.setItem('tsundere_ai_key', e.target.value);
                    }}
                    style={{ width: '100%', height: 42, backgroundColor: '#0B0E11', border: '1px solid #232A35', borderRadius: 8, color: '#EAECEF', padding: '0 10px' }}
                  />
                </div>

                <div>
                  <div style={{ fontSize: 13, color: '#848E9C', marginBottom: 4 }}>Имя модели (выберите или впишите)</div>
                  <input
                    list="ai-models-datalist"
                    value={aiModel}
                    onChange={(e) => {
                      setAiModel(e.target.value);
                      localStorage.setItem('tsundere_ai_model', e.target.value);
                    }}
                    style={{ width: '100%', height: 42, backgroundColor: '#0B0E11', border: '1px solid #232A35', borderRadius: 8, color: '#EAECEF', padding: '0 10px' }}
                  />
                  <datalist id="ai-models-datalist">
                    {availableModels.map((m) => (
                      <option key={m} value={m} />
                    ))}
                  </datalist>
                </div>
              </div>

              {aiProvider === 'gigachat_custom' && (
                <div style={{ marginBottom: 12 }}>
                  <div style={{ fontSize: 13, color: '#848E9C', marginBottom: 4 }}>Base URL (прокси GigaChat / OpenRouter / LM Studio)</div>
                  <input
                    value={customBaseUrl}
                    onChange={(e) => {
                      setCustomBaseUrl(e.target.value);
                      localStorage.setItem('tsundere_ai_base_url', e.target.value);
                    }}
                    style={{ width: '100%', height: 42, backgroundColor: '#0B0E11', border: '1px solid #232A35', borderRadius: 8, color: '#EAECEF', padding: '0 10px' }}
                  />
                  <div style={{ fontSize: 12, color: '#F7A600', marginTop: 4 }}>
                    Для GigaChat из-за ограничений браузера (CORS и OAuth) укажите свой прокси-URL или готовый Bearer-токен
                  </div>
                </div>
              )}

              <div style={{ display: 'flex', flexWrap: 'wrap', gap: 10, alignItems: 'center' }}>
                <button
                  onClick={handleLoadModels}
                  style={{ minHeight: 42, padding: '0 14px', borderRadius: 8, border: '1px solid #F7A600', backgroundColor: '#0B0E11', color: '#F7A600', fontWeight: 700, cursor: 'pointer', display: 'inline-flex', alignItems: 'center', gap: 6 }}
                >
                  <RefreshCw size={15} /> Загрузить модели
                </button>
                <button
                  onClick={handleTestAi}
                  style={{ minHeight: 42, padding: '0 14px', borderRadius: 8, border: '1px solid #F7A600', backgroundColor: 'rgba(247,166,0,0.15)', color: '#F7A600', fontWeight: 700, cursor: 'pointer' }}
                >
                  Тест выбранного ИИ
                </button>
                <button
                  onClick={handleRunDeepAnalysis}
                  disabled={aiAnalyzing}
                  style={{ minHeight: 42, padding: '0 18px', borderRadius: 8, border: 'none', backgroundColor: '#F7A600', color: '#0B0E11', fontWeight: 800, cursor: 'pointer' }}
                >
                  {aiAnalyzing ? 'Анализируем рынок…' : 'Глубокий ИИ-анализ'}
                </button>
                {aiTestMsg && <span style={{ fontSize: 13, color: '#0ECB81' }}>{aiTestMsg}</span>}
              </div>

              {aiAnalysisResult && (
                <div style={{ marginTop: 14, backgroundColor: '#0B0E11', border: '1px solid #F7A600', borderRadius: 10, padding: 14, display: 'flex', gap: 12 }}>
                  <img
                    src={mascotSrc}
                    alt="Tsundere BTC Analyst"
                    style={{ width: 48, height: 48, borderRadius: '50%', objectFit: 'cover', border: '1.5px solid #F7A600', flexShrink: 0 }}
                  />
                  <div style={{ whiteSpace: 'pre-wrap', lineHeight: 1.55, fontSize: 15 }}>{aiAnalysisResult}</div>
                </div>
              )}
            </div>

            {/* Interactive Market Chat with ./mascot.png Avatar */}
            <div style={{ backgroundColor: '#14181F', border: '1px solid #232A35', borderRadius: 10, padding: 16 }}>
              <h3 style={{ margin: '0 0 10px 0', fontSize: 16, display: 'flex', alignItems: 'center', gap: 8 }}>
                <MessageSquare size={18} color="#F7A600" /> Чат с Tsundere BTC по текущему рынку
              </h3>
              <div style={{ display: 'flex', flexWrap: 'wrap', gap: 8, marginBottom: 12 }}>
                {[
                  'Стоит ли входить прямо сейчас или ждать отката?',
                  'Где сейчас самый безопасный стоп-лосс?',
                  'Разбери, куда пойдет цена в ближайший час',
                  'Опасно ли сейчас брать высокое плечо?'
                ].map((q) => (
                  <button
                    key={q}
                    onClick={() => handleSendChat(q)}
                    style={{ padding: '7px 12px', borderRadius: 8, border: '1px solid rgba(247,166,0,0.45)', backgroundColor: '#0B0E11', color: '#F7A600', fontSize: 13, cursor: 'pointer' }}
                  >
                    {q}
                  </button>
                ))}
              </div>

              <div style={{ display: 'grid', gap: 10, marginBottom: 12 }}>
                {chatMessages.map((m) => (
                  <div
                    key={m.id}
                    style={{
                      display: 'flex',
                      gap: 10,
                      backgroundColor: m.role === 'user' ? 'rgba(247,166,0,0.12)' : '#0B0E11',
                      border: '1px solid #232A35',
                      borderRadius: 10,
                      padding: 12
                    }}
                  >
                    {m.role === 'assistant' && (
                      <img
                        src={mascotSrc}
                        alt="Tsundere Mascot"
                        style={{ width: 38, height: 38, borderRadius: '50%', objectFit: 'cover', border: '1.2px solid #F7A600', flexShrink: 0 }}
                      />
                    )}
                    <div style={{ flex: 1 }}>
                      <div style={{ fontSize: 12, color: m.role === 'user' ? '#F7A600' : '#0ECB81', fontWeight: 700, marginBottom: 4 }}>
                        {m.role === 'user' ? 'Вы' : 'Tsundere BTC · ИИ-аналитик'} · {m.timeStr}
                      </div>
                      <div style={{ whiteSpace: 'pre-wrap', fontSize: 15, lineHeight: 1.5 }}>{m.text}</div>
                    </div>
                  </div>
                ))}
              </div>

              <div style={{ display: 'flex', gap: 8 }}>
                <input
                  placeholder="Задайте вопрос по текущей цене BTC, уровням или стопу…"
                  value={chatInput}
                  onChange={(e) => setChatInput(e.target.value)}
                  onKeyDown={(e) => {
                    if (e.key === 'Enter') handleSendChat(chatInput);
                  }}
                  style={{ flex: 1, height: 44, backgroundColor: '#0B0E11', border: '1px solid #232A35', borderRadius: 8, color: '#EAECEF', padding: '0 12px' }}
                />
                <button
                  onClick={() => handleSendChat(chatInput)}
                  disabled={chatLoading}
                  style={{ height: 44, padding: '0 18px', borderRadius: 8, border: 'none', backgroundColor: '#F7A600', color: '#0B0E11', fontWeight: 800, cursor: 'pointer' }}
                >
                  {chatLoading ? '…' : 'Спросить'}
                </button>
              </div>
            </div>
          </div>
        )}

        {/* LEVERAGE & RISK TAB */}
        {activeTab === 'risk' && (
          <div style={{ backgroundColor: '#14181F', border: '1px solid #232A35', borderRadius: 10, padding: 16 }}>
            <h2 style={{ margin: '0 0 12px 0', fontSize: 18, color: '#F7A600' }}>Калькулятор плеч и риска Bybit (5x – 100x)</h2>
            <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(200px, 1fr))', gap: 10, marginBottom: 14 }}>
              <div>
                <div style={{ fontSize: 13, color: '#848E9C', marginBottom: 4 }}>Депозит ($)</div>
                <input
                  value={depositUsd}
                  onChange={(e) => setDepositUsd(e.target.value)}
                  style={{ width: '100%', height: 42, backgroundColor: '#0B0E11', border: '1px solid #232A35', borderRadius: 8, color: '#EAECEF', padding: '0 10px' }}
                />
              </div>
              <div>
                <div style={{ fontSize: 13, color: '#848E9C', marginBottom: 4 }}>Направление</div>
                <div style={{ display: 'flex', gap: 6 }}>
                  <button
                    onClick={() => setDirection('LONG')}
                    style={{ flex: 1, height: 42, borderRadius: 8, border: 'none', backgroundColor: direction === 'LONG' ? '#0ECB81' : '#0B0E11', color: direction === 'LONG' ? '#0B0E11' : '#EAECEF', fontWeight: 800, cursor: 'pointer' }}
                  >
                    Лонг ▲
                  </button>
                  <button
                    onClick={() => setDirection('SHORT')}
                    style={{ flex: 1, height: 42, borderRadius: 8, border: 'none', backgroundColor: direction === 'SHORT' ? '#F6465D' : '#0B0E11', color: direction === 'SHORT' ? '#0B0E11' : '#EAECEF', fontWeight: 800, cursor: 'pointer' }}
                  >
                    Шорт ▼
                  </button>
                </div>
              </div>
              <div>
                <div style={{ fontSize: 13, color: '#848E9C', marginBottom: 4 }}>Точка входа ($)</div>
                <input
                  placeholder={lastPrice > 0 ? String(lastPrice) : '97000'}
                  value={entryPriceInput}
                  onChange={(e) => setEntryPriceInput(e.target.value)}
                  style={{ width: '100%', height: 42, backgroundColor: '#0B0E11', border: '1px solid #232A35', borderRadius: 8, color: '#EAECEF', padding: '0 10px' }}
                />
              </div>
              <div>
                <div style={{ fontSize: 13, color: '#848E9C', marginBottom: 4 }}>Целевая цена выхода ($)</div>
                <input
                  placeholder="Авто (+/-1.5%)"
                  value={targetPriceInput}
                  onChange={(e) => setTargetPriceInput(e.target.value)}
                  style={{ width: '100%', height: 42, backgroundColor: '#0B0E11', border: '1px solid #232A35', borderRadius: 8, color: '#EAECEF', padding: '0 10px' }}
                />
              </div>
            </div>

            <div style={{ overflowX: 'auto' }}>
              <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: 14 }}>
                <thead>
                  <tr style={{ borderBottom: '1px solid #232A35', color: '#848E9C', textAlign: 'left' }}>
                    <th style={{ padding: 10 }}>Плечо</th>
                    <th style={{ padding: 10 }}>Объём позиции</th>
                    <th style={{ padding: 10 }}>Комиссия (Рын 0.11% / Лим 0.04%)</th>
                    <th style={{ padding: 10 }}>Цена ликвидации</th>
                    <th style={{ padding: 10 }}>Чистая прибыль у цели</th>
                  </tr>
                </thead>
                <tbody>
                  {leverageRows.map((r) => (
                    <tr
                      key={r.lev}
                      style={{
                        borderBottom: '1px solid #232A35',
                        backgroundColor: r.isDanger ? 'rgba(246,70,93,0.12)' : 'transparent'
                      }}
                    >
                      <td style={{ padding: 10, fontWeight: 800, color: r.isDanger ? '#F6465D' : '#F7A600' }}>
                        {r.lev}x {r.isDanger && <ShieldAlert size={14} style={{ verticalAlign: 'middle' }} />}
                      </td>
                      <td style={{ padding: 10, fontFamily: 'monospace' }}>${Math.round(r.posUsd).toLocaleString('en-US')}</td>
                      <td style={{ padding: 10, fontFamily: 'monospace' }}>
                        ${r.marketFee.toFixed(2)} / ${r.limitFee.toFixed(2)}
                      </td>
                      <td style={{ padding: 10, fontFamily: 'monospace', color: r.isDanger ? '#F6465D' : '#EAECEF' }}>
                        ${Math.round(r.liqPrice).toLocaleString('en-US')} ({r.distPct.toFixed(2)}%)
                      </td>
                      <td style={{ padding: 10, fontFamily: 'monospace', fontWeight: 700, color: r.netProfitUsd >= 0 ? '#0ECB81' : '#F6465D' }}>
                        {r.netProfitUsd >= 0 ? '+' : ''}${r.netProfitUsd.toFixed(2)} ({r.netProfitPct.toFixed(1)}%)
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        )}

        {/* GUIDE TAB (WITH ./mascot.png WELCOME CARD & FileReader -> localStorage CUSTOM UPLOADER) */}
        {activeTab === 'guide' && (
          <div style={{ display: 'grid', gap: 14 }}>
            <div style={{ backgroundColor: '#14181F', border: '1px solid #F7A600', borderRadius: 12, padding: 16, display: 'flex', alignItems: 'center', gap: 16 }}>
              <img
                src={mascotSrc}
                alt="Tsundere BTC Mascot"
                style={{ width: 82, height: 82, borderRadius: 14, objectFit: 'cover', border: '1.5px solid #F7A600', flexShrink: 0 }}
              />
              <div>
                <div style={{ display: 'inline-block', padding: '2px 8px', borderRadius: 6, backgroundColor: 'rgba(247,166,0,0.18)', color: '#F7A600', fontSize: 12, fontWeight: 800, marginBottom: 6 }}>
                  Tsundere BTC
                </div>
                <h2 style={{ margin: '0 0 6px 0', fontSize: 20 }}>Понятный гайд по терминалу за 2 минуты</h2>
                <div style={{ color: '#848E9C', fontSize: 14 }}>
                  Простыми словами: куда смотреть, что нажимать и как не потерять депозит на эмоциях
                </div>
              </div>
            </div>

            {/* 4-Step Quick Start */}
            <div style={{ backgroundColor: '#14181F', border: '1px solid #232A35', borderRadius: 10, padding: 16 }}>
              <h3 style={{ margin: '0 0 12px 0', color: '#F7A600', fontSize: 17 }}>
                <BookOpen size={18} style={{ verticalAlign: 'middle', marginRight: 6 }} />
                1. Быстрый старт за 4 шага
              </h3>
              <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(260px, 1fr))', gap: 10 }}>
                {[
                  { n: 1, t: 'Подключи ИИ в «Новости и ИИ»', b: 'Выбери Gemini (работает встроенный ключ) или укажи ключ OpenAI/DeepSeek/Claude и нажми «Тест выбранного ИИ».' },
                  { n: 2, t: 'Нажми «Глубокий ИИ-анализ»', b: 'Узнай общий фон дня, картину на 5м/1ч/4ч и главные уровни поддержки и сопротивления.' },
                  { n: 3, t: 'Открой «График» и проверь стакан', b: 'Смотри 5м для общей картины и 5с/10с для точного входа, сверяясь со стенами в стакане и ликвидациями.' },
                  { n: 4, t: 'Проверь «Плечи и риск»', b: 'Вбей свой депозит и точку входа, чтобы заранее знать комиссию Bybit и цену полной ликвидации.' }
                ].map((s) => (
                  <div key={s.n} style={{ backgroundColor: '#0B0E11', border: '1px solid #232A35', borderRadius: 10, padding: 12 }}>
                    <div style={{ fontWeight: 800, color: '#F7A600', marginBottom: 6 }}>Шаг {s.n}: {s.t}</div>
                    <div style={{ fontSize: 14, color: '#848E9C', lineHeight: 1.45 }}>{s.b}</div>
                  </div>
                ))}
              </div>
            </div>

            {/* Pre-trade checklist */}
            <div style={{ backgroundColor: '#14181F', border: '1px solid #232A35', borderRadius: 10, padding: 16 }}>
              <h3 style={{ margin: '0 0 12px 0', fontSize: 17 }}>
                <CheckCircle2 size={18} color="#0ECB81" style={{ verticalAlign: 'middle', marginRight: 6 }} />
                2. Интерактивный чек-лист перед входом в сделку
              </h3>
              {[
                'Проверил общий фон в «Новости и ИИ»',
                'Не захожу на самом пике резкой свечи (дождался отката)',
                'Проверил «Стены в стакане» — перед ценой нет огромной стены против меня',
                'Рассчитал комиссию и цену ликвидации в «Плечи и риск»',
                'Использую изолированную маржу и сразу ставлю стоп-лосс на Bybit'
              ].map((item, idx) => (
                <label
                  key={idx}
                  style={{
                    display: 'flex',
                    alignItems: 'center',
                    gap: 10,
                    padding: '10px 12px',
                    marginBottom: 6,
                    borderRadius: 8,
                    backgroundColor: checks[idx] ? 'rgba(14,203,129,0.14)' : '#0B0E11',
                    border: checks[idx] ? '1px solid #0ECB81' : '1px solid #232A35',
                    cursor: 'pointer'
                  }}
                >
                  <input
                    type="checkbox"
                    checked={checks[idx]}
                    onChange={(e) => {
                      const next = [...checks];
                      next[idx] = e.target.checked;
                      setChecks(next);
                    }}
                  />
                  <span>{item}</span>
                </label>
              ))}
            </div>

            {/* Custom Icon & Mascot Uploader (FileReader -> localStorage) */}
            <div style={{ backgroundColor: '#14181F', border: '1px solid #232A35', borderRadius: 10, padding: 16 }}>
              <h3 style={{ margin: '0 0 6px 0', fontSize: 17, color: '#F7A600' }}>
                <Upload size={18} style={{ verticalAlign: 'middle', marginRight: 6 }} />
                3. Своя аватарка и логотип (через FileReader → localStorage без пересборки)
              </h3>
              <p style={{ margin: '0 0 12px 0', fontSize: 13, color: '#848E9C' }}>
                Вы можете в любой момент загрузить свои картинки с компьютера или телефона — они сохранятся в localStorage и сразу заменят стандартные ./icon.png и ./mascot.png.
              </p>

              <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(260px, 1fr))', gap: 12 }}>
                <div style={{ backgroundColor: '#0B0E11', border: '1px solid #232A35', borderRadius: 10, padding: 14, display: 'flex', alignItems: 'center', gap: 12 }}>
                  <img src={iconSrc} alt="Icon Preview" style={{ width: 52, height: 52, borderRadius: '50%', objectFit: 'cover', border: '1.5px solid #F7A600' }} />
                  <div style={{ flex: 1 }}>
                    <div style={{ fontWeight: 700, marginBottom: 6 }}>Логотип шапки и уведомлений (icon.png)</div>
                    <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
                      <label style={{ padding: '6px 12px', borderRadius: 6, backgroundColor: '#F7A600', color: '#0B0E11', fontWeight: 700, fontSize: 13, cursor: 'pointer' }}>
                        Загрузить файл
                        <input type="file" accept="image/*" onChange={(e) => handleCustomImageUpload(e, 'icon')} style={{ display: 'none' }} />
                      </label>
                      {customIconDataUrl && (
                        <button
                          onClick={() => {
                            localStorage.removeItem('tsundere_custom_icon');
                            setCustomIconDataUrl('');
                            setBrandingStatus('Возвращена стандартная иконка ./icon.png');
                          }}
                          style={{ padding: '6px 10px', borderRadius: 6, border: '1px solid #232A35', backgroundColor: '#14181F', color: '#EAECEF', fontSize: 13, cursor: 'pointer' }}
                        >
                          Сброс
                        </button>
                      )}
                    </div>
                  </div>
                </div>

                <div style={{ backgroundColor: '#0B0E11', border: '1px solid #232A35', borderRadius: 10, padding: 14, display: 'flex', alignItems: 'center', gap: 12 }}>
                  <img src={mascotSrc} alt="Mascot Preview" style={{ width: 52, height: 52, borderRadius: 10, objectFit: 'cover', border: '1.5px solid #F7A600' }} />
                  <div style={{ flex: 1 }}>
                    <div style={{ fontWeight: 700, marginBottom: 6 }}>Маскот ИИ-аналитика и гайда (mascot.png)</div>
                    <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
                      <label style={{ padding: '6px 12px', borderRadius: 6, backgroundColor: '#F7A600', color: '#0B0E11', fontWeight: 700, fontSize: 13, cursor: 'pointer' }}>
                        Загрузить файл
                        <input type="file" accept="image/*" onChange={(e) => handleCustomImageUpload(e, 'mascot')} style={{ display: 'none' }} />
                      </label>
                      {customMascotDataUrl && (
                        <button
                          onClick={() => {
                            localStorage.removeItem('tsundere_custom_mascot');
                            setCustomMascotDataUrl('');
                            setBrandingStatus('Возвращён стандартный маскот ./mascot.png');
                          }}
                          style={{ padding: '6px 10px', borderRadius: 6, border: '1px solid #232A35', backgroundColor: '#14181F', color: '#EAECEF', fontSize: 13, cursor: 'pointer' }}
                        >
                          Сброс
                        </button>
                      )}
                    </div>
                  </div>
                </div>
              </div>

              {brandingStatus && <div style={{ marginTop: 10, fontSize: 13, color: '#0ECB81' }}>{brandingStatus}</div>}
            </div>
          </div>
        )}
      </main>
    </div>
  );
}
