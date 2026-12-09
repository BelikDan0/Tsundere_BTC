import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  createChart,
  IChartApi,
  IPriceLine,
  ISeriesApi,
  MouseEventParams,
  SeriesMarker,
  Time
} from 'lightweight-charts';
import {
  Activity,
  Bell,
  BookOpen,
  Calculator,
  CheckCircle2,
  ExternalLink,
  HelpCircle,
  MessageSquare,
  Minus,
  Plus,
  RefreshCw,
  Ruler,
  ShieldAlert,
  Sparkles,
  Trash2,
  Upload,
  Volume2,
  VolumeX
} from 'lucide-react';
import {
  AI_PROVIDER_OPTIONS,
  AiProviderId,
  AiRequestConfig,
  fetchProviderModels,
  isTextGenerationModelId,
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

interface RollingTrade {
  ts: number;
  usd: number;
  isBuy: boolean;
}

interface LiquidationDot {
  time: number;
  price: number;
  usd: number;
  isLongLiq: boolean; // true = выбили рост (лонги), false = выбили падение (шорты)
}

interface RadarAlertEvent {
  id: string;
  timeStr: string;
  title: string;
  detail: string;
  isBull: boolean;
}

interface NewsItem {
  id: string;
  title: string;
  source: string;
  url: string;
  publishedAt: number;
}

interface ChatMsg {
  id: string;
  role: 'user' | 'assistant';
  text: string;
  timeStr: string;
}

interface RulerPoint {
  price: number;
  x: number;
  y: number;
}

interface MacroTickerItem {
  symbol: string;
  priceStr: string;
  pct: number;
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

const INPUT_BASE_STYLE: React.CSSProperties = {
  boxSizing: 'border-box',
  width: '100%',
  minWidth: 0,
  height: 42,
  backgroundColor: '#0B0E11',
  border: '1px solid #232A35',
  borderRadius: 8,
  color: '#EAECEF',
  padding: '0 12px',
  fontSize: 14,
  outline: 'none'
};

export default function App() {
  const [activeTab, setActiveTab] = useState<TabId>('chart');
  const [isLargeScale, setIsLargeScale] = useState<boolean>(
    () => localStorage.getItem('tsundere_ui_scale') === 'large'
  );
  const [customIconDataUrl, setCustomIconDataUrl] = useState<string>(
    () => localStorage.getItem('tsundere_custom_icon') || ''
  );
  const [customMascotDataUrl, setCustomMascotDataUrl] = useState<string>(
    () => localStorage.getItem('tsundere_custom_mascot') || ''
  );

  const iconSrc = customIconDataUrl || './icon.png';
  const mascotSrc = customMascotDataUrl || './mascot.png';

  // Live Bybit Telemetry (Futures + Spot dual sockets)
  const [lastPrice, setLastPrice] = useState<number>(0);
  const [prevPrice, setPrevPrice] = useState<number>(0);
  const [pct24h, setPct24h] = useState<number>(0);
  const [futuresConnected, setFuturesConnected] = useState<boolean>(false);
  const [spotConnected, setSpotConnected] = useState<boolean>(false);
  const [wsReconnectNonce, setWsReconnectNonce] = useState<number>(0);
  const [fngValue, setFngValue] = useState<string>('—');
  const [fngLabel, setFngLabel] = useState<string>('Загрузка…');
  const [openInterestB, setOpenInterestB] = useState<number>(0);
  const [fundingRatePct, setFundingRatePct] = useState<number>(0);

  // Macro Ticker Strip (BTC, ETH, SOL, NASDAQ, S&P 500, DXY)
  const [ethTicker, setEthTicker] = useState<{ price: number; pct: number }>({ price: 3680, pct: 1.42 });
  const [solTicker, setSolTicker] = useState<{ price: number; pct: number }>({ price: 218.5, pct: 2.85 });

  // Chart & Tools State
  const [intervalId, setIntervalId] = useState<IntervalId>('5');
  const [chartType, setChartType] = useState<'candles' | 'line'>('candles');
  const [levelToolActive, setLevelToolActive] = useState<boolean>(false);
  const [savedLevels, setSavedLevels] = useState<number[]>([]);
  const [rulerToolActive, setRulerToolActive] = useState<boolean>(false);
  const [rulerPointA, setRulerPointA] = useState<RulerPoint | null>(null);
  const [rulerPointB, setRulerPointB] = useState<RulerPoint | null>(null);

  // Orderbook Walls (TOP-3 Asks & TOP-3 Bids from Map snapshot+delta)
  const [askWalls, setAskWalls] = useState<OrderWall[]>([]);
  const [bidWalls, setBidWalls] = useState<OrderWall[]>([]);

  // Rolling 5-minute Liquidations & Spot vs Futures 5m Balance
  const [longLiq5m, setLongLiq5m] = useState<number>(0);
  const [shortLiq5m, setShortLiq5m] = useState<number>(0);
  const [spotBuy5m, setSpotBuy5m] = useState<number>(0);
  const [spotSell5m, setSpotSell5m] = useState<number>(0);
  const [futBuy5m, setFutBuy5m] = useState<number>(0);
  const [futSell5m, setFutSell5m] = useState<number>(0);

  // Radar & Background Alarms
  const [soundEnabled, setSoundEnabled] = useState<boolean>(true);
  const [wakeLockEnabled, setWakeLockEnabled] = useState<boolean>(false);
  const [tr1mOn, setTr1mOn] = useState<boolean>(true);
  const [tr1mPct, setTr1mPct] = useState<string>('0.3');
  const [tr5mOn, setTr5mOn] = useState<boolean>(true);
  const [tr5mPct, setTr5mPct] = useState<string>('0.8');
  const [tr15mOn, setTr15mOn] = useState<boolean>(true);
  const [tr15mPct, setTr15mPct] = useState<string>('1.5');
  const [trLiqOn, setTrLiqOn] = useState<boolean>(true);
  const [trLiqUsd, setTrLiqUsd] = useState<string>('300000');
  const [tgToken, setTgToken] = useState<string>(() => localStorage.getItem('tsundere_tg_token') || '');
  const [tgChatId, setTgChatId] = useState<string>(() => localStorage.getItem('tsundere_tg_chat') || '');
  const [tgStatus, setTgStatus] = useState<string>('');
  const [radarHistory, setRadarHistory] = useState<RadarAlertEvent[]>([]);

  // Multi-provider AI & News State
  const [aiProvider, setAiProvider] = useState<AiProviderId>(
    () => (localStorage.getItem('tsundere_ai_provider') as AiProviderId) || 'gemini'
  );
  const [aiKey, setAiKey] = useState<string>(() => localStorage.getItem('tsundere_ai_key') || '');
  const [aiModel, setAiModel] = useState<string>(
    () => localStorage.getItem('tsundere_ai_model') || 'gemini-2.5-flash'
  );
  const [manualModelMode, setManualModelMode] = useState<boolean>(false);
  const [customBaseUrl, setCustomBaseUrl] = useState<string>(
    () => localStorage.getItem('tsundere_ai_base_url') || 'https://openrouter.ai/api/v1'
  );
  const [availableModels, setAvailableModels] = useState<string[]>(() => {
    const savedProvider = (localStorage.getItem('tsundere_ai_provider') as AiProviderId) || 'gemini';
    return (
      AI_PROVIDER_OPTIONS.find((p) => p.id === savedProvider)?.defaultModels ||
      AI_PROVIDER_OPTIONS[0].defaultModels
    );
  });
  const [isLoadingModels, setIsLoadingModels] = useState<boolean>(false);
  const [aiTestMsg, setAiTestMsg] = useState<string>('');
  const [manualNewsInput, setManualNewsInput] = useState<string>('');
  const [aiAnalyzing, setAiAnalyzing] = useState<boolean>(false);
  const [aiAnalysisResult, setAiAnalysisResult] = useState<string>('');
  const [newsList, setNewsList] = useState<NewsItem[]>([]);
  const [isLoadingNews, setIsLoadingNews] = useState<boolean>(false);
  const [newsUpdatedStr, setNewsUpdatedStr] = useState<string>('');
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

  // Refs for Chart, Orderbook Maps, Rolling Windows
  const chartContainerRef = useRef<HTMLDivElement | null>(null);
  const chartApiRef = useRef<IChartApi | null>(null);
  const candleSeriesRef = useRef<ISeriesApi<'Candlestick'> | null>(null);
  const lineSeriesRef = useRef<ISeriesApi<'Line'> | null>(null);
  const priceLineObjsRef = useRef<IPriceLine[]>([]);
  const candlesBufferRef = useRef<CandleBar[]>([]);
  const liqDotsRef = useRef<LiquidationDot[]>([]);

  // Persistent Orderbook Maps (snapshot + delta merge)
  const bidsMapRef = useRef<Map<number, number>>(new Map());
  const asksMapRef = useRef<Map<number, number>>(new Map());
  const latestPriceRef = useRef<number>(0);

  // Rolling 5-minute trade & liquidation buffers
  const spotTrades5mRef = useRef<RollingTrade[]>([]);
  const futTrades5mRef = useRef<RollingTrade[]>([]);
  const liqEvents5mRef = useRef<Array<{ ts: number; usd: number; isLongLiq: boolean }>>([]);
  const priceHistoryRef = useRef<Array<{ ts: number; price: number }>>([]);
  const lastAlertTsRef = useRef<number>(0);

  // Sync Refs for event handlers inside chart subscription
  const levelToolActiveRef = useRef<boolean>(false);
  const rulerToolActiveRef = useRef<boolean>(false);
  const chartTypeRef = useRef<'candles' | 'line'>('candles');
  const intervalIdRef = useRef<IntervalId>('5');
  useEffect(() => {
    levelToolActiveRef.current = levelToolActive;
  }, [levelToolActive]);
  useEffect(() => {
    rulerToolActiveRef.current = rulerToolActive;
  }, [rulerToolActive]);
  useEffect(() => {
    chartTypeRef.current = chartType;
  }, [chartType]);
  useEffect(() => {
    intervalIdRef.current = intervalId;
  }, [intervalId]);
  useEffect(() => {
    if (lastPrice > 0) latestPriceRef.current = lastPrice;
  }, [lastPrice]);

  // Sync window title with live BTC price
  useEffect(() => {
    if (lastPrice > 0) {
      const arrow = lastPrice >= prevPrice ? '▲' : '▼';
      document.title = `$${Math.round(lastPrice).toLocaleString('en-US')} ${arrow} Tsundere BTC`;
    } else {
      document.title = 'Tsundere BTC';
    }
  }, [lastPrice, prevPrice]);

  // Recompute TOP-3 Ask Walls & TOP-3 Bid Walls from bidsMapRef and asksMapRef
  const recomputeOrderbookWalls = useCallback(() => {
    const refPrice = latestPriceRef.current;
    const allAsks: OrderWall[] = [];
    asksMapRef.current.forEach((sizeBtc, price) => {
      if (sizeBtc > 0 && (refPrice <= 0 || price >= refPrice * 0.9995)) {
        allAsks.push({ price, sizeBtc, totalUsd: price * sizeBtc });
      }
    });
    const allBids: OrderWall[] = [];
    bidsMapRef.current.forEach((sizeBtc, price) => {
      if (sizeBtc > 0 && (refPrice <= 0 || price <= refPrice * 1.0005)) {
        allBids.push({ price, sizeBtc, totalUsd: price * sizeBtc });
      }
    });

    const majorAsks = allAsks.filter((w) => w.totalUsd >= 10_000);
    const asksPool = majorAsks.length >= 3 ? majorAsks : allAsks;
    const top3Asks = asksPool
      .sort((a, b) => b.totalUsd - a.totalUsd)
      .slice(0, 3)
      .sort((a, b) => b.price - a.price);

    const majorBids = allBids.filter((w) => w.totalUsd >= 10_000);
    const bidsPool = majorBids.length >= 3 ? majorBids : allBids;
    const top3Bids = bidsPool
      .sort((a, b) => b.totalUsd - a.totalUsd)
      .slice(0, 3)
      .sort((a, b) => b.price - a.price);

    setAskWalls(top3Asks);
    setBidWalls(top3Bids);
  }, []);

  // Multi-source Crypto News Fetcher (CryptoCompare + CoinDesk + ForkLog)
  const refreshNewsFeed = useCallback(async () => {
    setIsLoadingNews(true);
    const collected: NewsItem[] = [];

    // 1. CryptoCompare News API
    try {
      const r = await fetch('https://min-api.cryptocompare.com/data/v2/news/?lang=EN&categories=BTC');
      const d = await r.json();
      const items = (d?.Data || []).slice(0, 8);
      for (const n of items) {
        if (n?.title) {
          collected.push({
            id: `cc_${n.id || n.published_on}`,
            title: String(n.title),
            source: String(n.source_info?.name || n.source || 'CryptoCompare'),
            url: String(n.url || 'https://www.bybit.com'),
            publishedAt: Number(n.published_on || Math.floor(Date.now() / 1000)) * 1000
          });
        }
      }
    } catch {
      // continue with other sources
    }

    // 2. CoinDesk RSS via rss2json
    try {
      const r = await fetch(
        'https://api.rss2json.com/v1/api.json?rss_url=https%3A%2F%2Fwww.coindesk.com%2Farc%2Foutboundfeeds%2Frss%2F'
      );
      const d = await r.json();
      for (const item of (d?.items || []).slice(0, 5)) {
        if (item?.title) {
          collected.push({
            id: `cd_${item.guid || item.pubDate}`,
            title: String(item.title),
            source: 'CoinDesk',
            url: String(item.link || 'https://www.coindesk.com'),
            publishedAt: item.pubDate ? new Date(item.pubDate).getTime() : Date.now()
          });
        }
      }
    } catch {
      // continue
    }

    // 3. ForkLog RSS (Russian crypto news) via rss2json
    try {
      const r = await fetch(
        'https://api.rss2json.com/v1/api.json?rss_url=https%3A%2F%2Fforklog.com%2Ffeed'
      );
      const d = await r.json();
      for (const item of (d?.items || []).slice(0, 6)) {
        if (item?.title) {
          collected.push({
            id: `fl_${item.guid || item.pubDate}`,
            title: String(item.title),
            source: 'ForkLog (RU)',
            url: String(item.link || 'https://forklog.com'),
            publishedAt: item.pubDate ? new Date(item.pubDate).getTime() : Date.now()
          });
        }
      }
    } catch {
      // continue
    }

    if (collected.length > 0) {
      const deduped = Array.from(new Map(collected.map((x) => [x.title, x])).values())
        .sort((a, b) => b.publishedAt - a.publishedAt)
        .slice(0, 15);
      setNewsList(deduped);
      setNewsUpdatedStr(new Date().toLocaleTimeString());
    }
    setIsLoadingNews(false);
  }, []);

  // Fetch Fear & Greed Index, Macro Tickers, Initial Orderbook & Initial 5m Trades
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

    refreshNewsFeed();

    // Seed ETH & SOL live tickers from Bybit REST
    const fetchMacroCrypto = () => {
      fetch('https://api.bybit.com/v5/market/tickers?category=linear&symbol=ETHUSDT')
        .then((r) => r.json())
        .then((d) => {
          const t = d?.result?.list?.[0];
          if (t) {
            setEthTicker({
              price: Number(t.lastPrice) || 3680,
              pct: (Number(t.price24hPcnt) || 0) * 100
            });
          }
        })
        .catch(() => {});
      fetch('https://api.bybit.com/v5/market/tickers?category=linear&symbol=SOLUSDT')
        .then((r) => r.json())
        .then((d) => {
          const t = d?.result?.list?.[0];
          if (t) {
            setSolTicker({
              price: Number(t.lastPrice) || 218.5,
              pct: (Number(t.price24hPcnt) || 0) * 100
            });
          }
        })
        .catch(() => {});
    };
    fetchMacroCrypto();
    const macroTimer = setInterval(fetchMacroCrypto, 15000);

    // Seed initial Orderbook snapshot from REST so walls appear immediately
    fetch('https://api.bybit.com/v5/market/orderbook?category=linear&symbol=BTCUSDT&limit=50')
      .then((r) => r.json())
      .then((d) => {
        const asks: string[][] = d?.result?.a || [];
        const bids: string[][] = d?.result?.b || [];
        if (asks.length > 0 || bids.length > 0) {
          asksMapRef.current.clear();
          bidsMapRef.current.clear();
          for (const [pStr, sStr] of asks) {
            const p = Number(pStr);
            const s = Number(sStr);
            if (p > 0 && s > 0) asksMapRef.current.set(p, s);
          }
          for (const [pStr, sStr] of bids) {
            const p = Number(pStr);
            const s = Number(sStr);
            if (p > 0 && s > 0) bidsMapRef.current.set(p, s);
          }
          recomputeOrderbookWalls();
        }
      })
      .catch(() => {});

    // Seed initial recent trades for Spot and Futures so Spot vs Futures 5m balance is populated immediately
    const now = Date.now();
    fetch('https://api.bybit.com/v5/market/recent-trade?category=spot&symbol=BTCUSDT&limit=60')
      .then((r) => r.json())
      .then((d) => {
        const list = d?.result?.list || [];
        for (const t of list) {
          const usd = Number(t.price) * Number(t.size);
          const ts = Number(t.time) || now;
          if (usd > 0) {
            spotTrades5mRef.current.push({ ts, usd, isBuy: t.side === 'Buy' });
          }
        }
      })
      .catch(() => {});

    fetch('https://api.bybit.com/v5/market/recent-trade?category=linear&symbol=BTCUSDT&limit=100')
      .then((r) => r.json())
      .then((d) => {
        const list = d?.result?.list || [];
        for (const t of list) {
          const usd = Number(t.price) * Number(t.size);
          const ts = Number(t.time) || now;
          if (usd > 0) {
            futTrades5mRef.current.push({ ts, usd, isBuy: t.side === 'Buy' });
          }
        }
      })
      .catch(() => {});

    return () => clearInterval(macroTimer);
  }, [recomputeOrderbookWalls, refreshNewsFeed]);

  // Rolling 5-minute aggregator timer (updates Spot vs Futures & 5m Liquidations every second)
  useEffect(() => {
    const timer = setInterval(() => {
      const cutoff = Date.now() - 5 * 60 * 1000;

      spotTrades5mRef.current = spotTrades5mRef.current.filter((t) => t.ts >= cutoff);
      let sBuy = 0;
      let sSell = 0;
      for (const t of spotTrades5mRef.current) {
        if (t.isBuy) sBuy += t.usd;
        else sSell += t.usd;
      }
      setSpotBuy5m(sBuy);
      setSpotSell5m(sSell);

      futTrades5mRef.current = futTrades5mRef.current.filter((t) => t.ts >= cutoff);
      let fBuy = 0;
      let fSell = 0;
      for (const t of futTrades5mRef.current) {
        if (t.isBuy) fBuy += t.usd;
        else fSell += t.usd;
      }
      setFutBuy5m(fBuy);
      setFutSell5m(fSell);

      liqEvents5mRef.current = liqEvents5mRef.current.filter((e) => e.ts >= cutoff);
      let lLiq = 0;
      let sLiq = 0;
      for (const e of liqEvents5mRef.current) {
        if (e.isLongLiq) lLiq += e.usd;
        else sLiq += e.usd;
      }
      setLongLiq5m(lLiq);
      setShortLiq5m(sLiq);
    }, 1000);
    return () => clearInterval(timer);
  }, []);

  // Render bars & liquidation markers onto lightweight-charts
  const renderBarsOnChart = useCallback((bars: CandleBar[]) => {
    if (!candleSeriesRef.current || !lineSeriesRef.current) return;
    if (chartTypeRef.current === 'candles') {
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
      // Attach liquidation markers to matching candle times
      if (bars.length > 0 && liqDotsRef.current.length > 0) {
        const minTime = bars[0].time;
        const markers: SeriesMarker<Time>[] = [];
        for (const dot of liqDotsRef.current) {
          if (dot.time >= minTime) {
            let closestBar = bars[bars.length - 1];
            for (let i = bars.length - 1; i >= 0; i--) {
              if (bars[i].time <= dot.time) {
                closestBar = bars[i];
                break;
              }
            }
            markers.push({
              time: closestBar.time as Time,
              position: dot.isLongLiq ? 'belowBar' : 'aboveBar',
              color: dot.isLongLiq ? '#F6465D' : '#0ECB81',
              shape: 'circle',
              text: dot.isLongLiq ? 'Выбили рост' : 'Выбили падение'
            });
          }
        }
        const uniqueMarkers = Array.from(
          new Map(markers.map((m) => [`${String(m.time)}_${m.position}`, m])).values()
        ).sort((a, b) => Number(a.time) - Number(b.time));
        candleSeriesRef.current.setMarkers(uniqueMarkers);
      }
    } else {
      candleSeriesRef.current.setData([]);
      lineSeriesRef.current.setData(
        bars.map((b) => ({
          time: b.time as Time,
          value: b.close
        }))
      );
    }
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
  }, [intervalId, chartType, renderBarsOnChart]);

  // Initialize lightweight-charts with ResizeObserver so right price scale ($) NEVER gets clipped
  useEffect(() => {
    const el = chartContainerRef.current;
    if (!el) return;

    const initialWidth = Math.max(260, Math.floor(el.getBoundingClientRect().width || el.clientWidth || 720));

    const chart = createChart(el, {
      width: initialWidth,
      height: 430,
      layout: {
        background: { color: '#0B0E11' },
        textColor: '#EAECEF',
        fontSize: 12
      },
      grid: {
        vertLines: { color: '#1A2029' },
        horzLines: { color: '#1A2029' }
      },
      crosshair: {
        mode: 0
      },
      timeScale: {
        timeVisible: true,
        secondsVisible: true,
        borderColor: '#232A35',
        rightOffset: 6,
        barSpacing: 9
      },
      rightPriceScale: {
        visible: true,
        borderColor: '#232A35',
        autoScale: true,
        entireTextOnly: true,
        minimumWidth: 84,
        scaleMargins: {
          top: 0.1,
          bottom: 0.1
        }
      }
    });

    const candleSeries = chart.addCandlestickSeries({
      upColor: '#0ECB81',
      downColor: '#F6465D',
      borderVisible: false,
      wickUpColor: '#0ECB81',
      wickDownColor: '#F6465D',
      priceFormat: {
        type: 'price',
        precision: 1,
        minMove: 0.1
      }
    });

    const lineSeries = chart.addLineSeries({
      color: '#F7A600',
      lineWidth: 2,
      priceFormat: {
        type: 'price',
        precision: 1,
        minMove: 0.1
      }
    });

    chartApiRef.current = chart;
    candleSeriesRef.current = candleSeries;
    lineSeriesRef.current = lineSeries;

    // Click handler for «Линия уровня» (createPriceLine) and «Линейка %» (Point A -> Point B)
    const handleChartClick = (param: MouseEventParams<Time>) => {
      if (!param.point) return;
      const activeSeries =
        chartTypeRef.current === 'candles' ? candleSeriesRef.current : lineSeriesRef.current;
      if (!activeSeries) return;

      const clickedPrice = activeSeries.coordinateToPrice(param.point.y);
      if (clickedPrice === null || clickedPrice <= 0) return;

      if (levelToolActiveRef.current && candleSeriesRef.current) {
        const lineObj = candleSeriesRef.current.createPriceLine({
          price: Number(clickedPrice),
          color: '#F7A600',
          lineWidth: 2,
          lineStyle: 2,
          axisLabelVisible: true,
          title: `Уровень $${Math.round(Number(clickedPrice)).toLocaleString('en-US')}`
        });
        priceLineObjsRef.current.push(lineObj);
        setSavedLevels((prev) => [...prev, Number(clickedPrice)]);
        return;
      }

      if (rulerToolActiveRef.current) {
        const pt: RulerPoint = {
          price: Number(clickedPrice),
          x: param.point.x,
          y: param.point.y
        };
        setRulerPointA((prevA) => {
          if (!prevA) {
            setRulerPointB(null);
            return pt;
          }
          setRulerPointB((prevB) => {
            if (!prevB) {
              return pt;
            }
            // Third click starts a fresh measurement at Point A
            return null;
          });
          return prevA;
        });
      }
    };

    chart.subscribeClick(handleChartClick);

    // ResizeObserver guarantees the right price scale ($) always fits inside Electron / narrow viewports
    const resizeObserver = new ResizeObserver((entries) => {
      for (const entry of entries) {
        const newWidth = Math.floor(entry.contentRect.width);
        if (newWidth > 100 && chartApiRef.current) {
          chartApiRef.current.applyOptions({ width: newWidth });
        }
      }
    });
    resizeObserver.observe(el);

    return () => {
      resizeObserver.disconnect();
      chart.unsubscribeClick(handleChartClick);
      chart.remove();
    };
  }, []);

  // Clear all user-placed horizontal price lines
  const clearAllPriceLines = () => {
    if (candleSeriesRef.current) {
      for (const line of priceLineObjsRef.current) {
        try {
          candleSeriesRef.current.removePriceLine(line);
        } catch {
          // ignore
        }
      }
    }
    priceLineObjsRef.current = [];
    setSavedLevels([]);
  };

  // Zoom In / Out / Reset buttons for Chart
  const handleChartZoom = (directionFactor: 'in' | 'out' | 'reset') => {
    const chart = chartApiRef.current;
    if (!chart) return;
    const ts = chart.timeScale();
    if (directionFactor === 'reset') {
      ts.resetTimeScale();
      chart.priceScale('right').applyOptions({ autoScale: true });
      return;
    }
    const range = ts.getVisibleLogicalRange();
    if (!range) return;
    const span = Math.max(10, range.to - range.from);
    const center = (range.from + range.to) / 2;
    const nextSpan = directionFactor === 'in' ? Math.max(12, span * 0.72) : Math.min(450, span * 1.38);
    ts.setVisibleLogicalRange({
      from: center - nextSpan / 2,
      to: center + nextSpan / 2
    });
  };

  // Live Bybit Dual WebSockets (Futures linear + Spot) + Web Worker background heartbeat
  useEffect(() => {
    let futWs: WebSocket | null = null;
    let spotWs: WebSocket | null = null;
    let isDisposed = false;

    const workerCode = `
      setInterval(() => {
        postMessage('tick');
      }, 20000);
    `;
    const workerBlob = new Blob([workerCode], { type: 'application/javascript' });
    const workerUrl = URL.createObjectURL(workerBlob);
    const worker = new Worker(workerUrl);

    const connectFutures = () => {
      if (isDisposed) return;
      futWs = new WebSocket('wss://stream.bybit.com/v5/public/linear');
      futWs.onopen = () => {
        setFuturesConnected(true);
        futWs?.send(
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
      futWs.onmessage = (ev) => {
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
            if (msg.data.openInterestValue !== undefined) {
              setOpenInterestB(Number(msg.data.openInterestValue) / 1e9);
            }
            if (msg.data.fundingRate !== undefined) {
              setFundingRatePct(Number(msg.data.fundingRate) * 100);
            }
          } else if (msg.topic === 'publicTrade.BTCUSDT' && Array.isArray(msg.data)) {
            const nowMs = Date.now();
            for (const tr of msg.data) {
              const p = Number(tr?.p);
              const v = Number(tr?.v);
              if (p > 0 && v > 0) {
                futTrades5mRef.current.push({
                  ts: Number(tr.T) || nowMs,
                  usd: p * v,
                  isBuy: tr.S === 'Buy'
                });
              }
            }
            const lastTrade = msg.data[msg.data.length - 1];
            const price = Number(lastTrade?.p);
            const tsSec = Math.floor(Number(lastTrade?.T || nowMs) / 1000);
            if (price > 0) {
              setLastPrice((old) => {
                if (old > 0) setPrevPrice(old);
                return price;
              });
              updateLiveCandle(price, tsSec);
              checkRadarThresholds(price, nowMs);
            }
          } else if (msg.topic === 'orderbook.50.BTCUSDT' && msg.data) {
            // Merge snapshot + delta into bidsMapRef and asksMapRef (delete when size === 0)
            const isSnapshot = msg.type === 'snapshot';
            if (isSnapshot) {
              asksMapRef.current.clear();
              bidsMapRef.current.clear();
            }
            const asks: string[][] = msg.data.a || [];
            const bids: string[][] = msg.data.b || [];
            for (const row of asks) {
              const price = Number(row[0]);
              const size = Number(row[1]);
              if (price > 0) {
                if (size === 0) asksMapRef.current.delete(price);
                else asksMapRef.current.set(price, size);
              }
            }
            for (const row of bids) {
              const price = Number(row[0]);
              const size = Number(row[1]);
              if (price > 0) {
                if (size === 0) bidsMapRef.current.delete(price);
                else bidsMapRef.current.set(price, size);
              }
            }
            recomputeOrderbookWalls();
          } else if (msg.topic === 'allLiquidation.BTCUSDT' && Array.isArray(msg.data)) {
            const nowMs = Date.now();
            for (const liq of msg.data) {
              const price = Number(liq.p);
              const size = Number(liq.v);
              const usd = price * size;
              // On Bybit allLiquidation, side='Buy' means a Long position was liquidated, 'Sell' means a Short was liquidated
              const isLongLiq = liq.S === 'Buy';
              if (usd > 0) {
                liqEvents5mRef.current.push({ ts: nowMs, usd, isLongLiq });
                liqDotsRef.current = [
                  ...liqDotsRef.current.slice(-39),
                  { time: Math.floor(nowMs / 1000), price, usd, isLongLiq }
                ];
              }
            }
          }
        } catch {
          // ignore malformed frame
        }
      };
      futWs.onclose = () => {
        setFuturesConnected(false);
        if (!isDisposed) setTimeout(connectFutures, 2500);
      };
    };

    const connectSpot = () => {
      if (isDisposed) return;
      spotWs = new WebSocket('wss://stream.bybit.com/v5/public/spot');
      spotWs.onopen = () => {
        setSpotConnected(true);
        spotWs?.send(
          JSON.stringify({
            op: 'subscribe',
            args: ['publicTrade.BTCUSDT']
          })
        );
      };
      spotWs.onmessage = (ev) => {
        try {
          const msg = JSON.parse(ev.data);
          if (msg.topic === 'publicTrade.BTCUSDT' && Array.isArray(msg.data)) {
            const nowMs = Date.now();
            for (const tr of msg.data) {
              const p = Number(tr?.p);
              const v = Number(tr?.v);
              if (p > 0 && v > 0) {
                spotTrades5mRef.current.push({
                  ts: Number(tr.T) || nowMs,
                  usd: p * v,
                  isBuy: tr.S === 'Buy'
                });
              }
            }
          }
        } catch {
          // ignore
        }
      };
      spotWs.onclose = () => {
        setSpotConnected(false);
        if (!isDisposed) setTimeout(connectSpot, 2500);
      };
    };

    connectFutures();
    connectSpot();

    worker.onmessage = () => {
      if (futWs && futWs.readyState === WebSocket.OPEN) {
        futWs.send(JSON.stringify({ op: 'ping' }));
      }
      if (spotWs && spotWs.readyState === WebSocket.OPEN) {
        spotWs.send(JSON.stringify({ op: 'ping' }));
      }
    };

    return () => {
      isDisposed = true;
      worker.terminate();
      URL.revokeObjectURL(workerUrl);
      futWs?.close();
      spotWs?.close();
    };
  }, [recomputeOrderbookWalls, wsReconnectNonce]);

  const updateLiveCandle = (price: number, tsSec: number) => {
    const bars = candlesBufferRef.current;
    const tf = intervalIdRef.current;
    const bucketSec =
      tf === '1s'
        ? 1
        : tf === '5s'
          ? 5
          : tf === '10s'
            ? 10
            : tf === '30s'
              ? 30
              : tf === '1'
                ? 60
                : tf === '5'
                  ? 300
                  : tf === '15'
                    ? 900
                    : tf === '60'
                      ? 3600
                      : tf === '240'
                        ? 14400
                        : 86400;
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
      const AudioCtx =
        window.AudioContext ||
        (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext;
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

    const fireAlert = (title: string, detail: string, isBull: boolean) => {
      lastAlertTsRef.current = nowMs;
      setRadarHistory((prev) => [
        { id: String(nowMs), timeStr: new Date().toLocaleTimeString(), title, detail, isBull },
        ...prev.slice(0, 29)
      ]);
      playAlertSiren(isBull);
      triggerSystemNotification(title, detail);
    };

    const p1m = findOldPrice(60_000);
    const chg1m = ((price - p1m) / p1m) * 100;
    if (tr1mOn && Math.abs(chg1m) >= (parseFloat(tr1mPct) || 0.3)) {
      const isBull = chg1m > 0;
      fireAlert(
        isBull ? 'Быстрый импульс ВВЕРХ (1м)' : 'Быстрый пролив ВНИЗ (1м)',
        `Изменение ${chg1m >= 0 ? '+' : ''}${chg1m.toFixed(2)}% за 1м · Цена $${price.toLocaleString('en-US')}`,
        isBull
      );
      return;
    }

    const p5m = findOldPrice(5 * 60_000);
    const chg5m = ((price - p5m) / p5m) * 100;
    if (tr5mOn && Math.abs(chg5m) >= (parseFloat(tr5mPct) || 0.8)) {
      const isBull = chg5m > 0;
      fireAlert(
        isBull ? 'Новостной рывок ВВЕРХ (5м)' : 'Новостной обвал ВНИЗ (5м)',
        `Изменение ${chg5m >= 0 ? '+' : ''}${chg5m.toFixed(2)}% за 5м · Цена $${price.toLocaleString('en-US')}`,
        isBull
      );
      return;
    }

    const p15m = findOldPrice(15 * 60_000);
    const chg15m = ((price - p15m) / p15m) * 100;
    if (tr15mOn && Math.abs(chg15m) >= (parseFloat(tr15mPct) || 1.5)) {
      const isBull = chg15m > 0;
      fireAlert(
        isBull ? 'Сильный памп ВВЕРХ (15м)' : 'Сильный пролив ВНИЗ (15м)',
        `Изменение ${chg15m >= 0 ? '+' : ''}${chg15m.toFixed(2)}% за 15м · Цена $${price.toLocaleString('en-US')}`,
        isBull
      );
      return;
    }

    // 1-minute liquidation flush check
    if (trLiqOn) {
      const oneMinAgo = nowMs - 60_000;
      const liq1mTotal = liqEvents5mRef.current
        .filter((e) => e.ts >= oneMinAgo)
        .reduce((acc, e) => acc + e.usd, 0);
      if (liq1mTotal >= (parseFloat(trLiqUsd) || 300_000)) {
        fireAlert(
          'Крупный смыв ликвидаций за 1 мин!',
          `Сгорело позиций на $${Math.round(liq1mTotal).toLocaleString('en-US')} · Возможен разворот`,
          false
        );
      }
    }
  };

  // Screen Wake Lock
  const toggleWakeLock = async () => {
    const next = !wakeLockEnabled;
    setWakeLockEnabled(next);
    if (next && 'wakeLock' in navigator) {
      try {
        await (
          navigator as unknown as { wakeLock: { request: (t: string) => Promise<unknown> } }
        ).wakeLock.request('screen');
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
      setIsLoadingModels(true);
      setAiTestMsg('Загружаем текстовые модели провайдера…');
      const models = await fetchProviderModels(currentAiConfig());
      const filtered = models.filter(isTextGenerationModelId);
      const finalModels = filtered.length > 0 ? filtered : models;
      setAvailableModels(finalModels);
      if (finalModels.length > 0 && !finalModels.includes(aiModel)) {
        setAiModel(finalModels[0]);
        localStorage.setItem('tsundere_ai_model', finalModels[0]);
      }
      setManualModelMode(false);
      setAiTestMsg(`Загружено текстовых моделей: ${finalModels.length} (откройте выпадающий список)`);
    } catch (err) {
      setAiTestMsg(`Ошибка загрузки моделей: ${(err as Error).message}`);
    } finally {
      setIsLoadingModels(false);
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
        .slice(0, 12)
        .map((n, i) => `${i + 1}. [${n.source}] ${n.title}`)
        .join('\n');
      const asksText = askWalls
        .map((w) => `$${w.price.toLocaleString('en-US')} ($${Math.round(w.totalUsd).toLocaleString('en-US')})`)
        .join(', ');
      const bidsText = bidWalls
        .map((w) => `$${w.price.toLocaleString('en-US')} ($${Math.round(w.totalUsd).toLocaleString('en-US')})`)
        .join(', ');
      const spotNet = spotBuy5m - spotSell5m;
      const futNet = futBuy5m - futSell5m;

      const prompt = `Текущая цена BTCUSDT на Bybit: $${lastPrice || 97000} (${pct24h.toFixed(2)}% за 24ч).
Индекс страха и жадности: ${fngValue} (${fngLabel}).
Открытый интерес (OI): $${openInterestB.toFixed(2)}B, Ставка финансирования: ${fundingRatePct.toFixed(4)}%.
Стены продаж сверху (сопротивление): ${asksText || 'нет крупных стен'}.
Стены покупок снизу (поддержка): ${bidsText || 'нет крупных стен'}.
Баланс за 5 минут — Спот: ${spotNet >= 0 ? '+' : ''}$${Math.round(spotNet).toLocaleString('en-US')}, Фьючерсы: ${futNet >= 0 ? '+' : ''}$${Math.round(futNet).toLocaleString('en-US')}.
Ликвидации за 5м: Лонги $${Math.round(longLiq5m).toLocaleString('en-US')}, Шорты $${Math.round(shortLiq5m).toLocaleString('en-US')}.
${manualNewsInput.trim() ? `СРОЧНАЯ НОВОСТЬ ОТ ПОЛЬЗОВАТЕЛЯ: ${manualNewsInput.trim()}\n` : ''}Свежие новости крипторынка:
${newsText}

Сделай глубокий разбор рынка простым русским языком по 4 блокам:
1. Картина по таймфреймам (5м, 1ч, 4ч).
2. Стены в стакане, реальный спрос (Спот против Фьючерсов) и ликвидации.
3. Важные новости против информационного шума.
4. Два конкретных сценария (Вверх и Вниз с уровнями входа/стопа) + рекомендация по плечу и риску.`;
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
      const spotNet = spotBuy5m - spotSell5m;
      const futNet = futBuy5m - futSell5m;
      const contextHeader = `Живая цена BTCUSDT на Bybit: $${lastPrice || 97000} (${pct24h.toFixed(2)}%). Спот 5м дельта: $${Math.round(spotNet)}, Фьючерсы 5м дельта: $${Math.round(futNet)}. Лонг-ликвидации 5м: $${Math.round(longLiq5m)}, Шорт-ликвидации 5м: $${Math.round(shortLiq5m)}.`;
      const reply = await sendAiCompletion(
        currentAiConfig(),
        `Ты — ИИ-аналитик Tsundere BTC. ${contextHeader} Отвечай конкретно, простыми словами на русском языке.`,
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

  // Spot vs Futures 5-minute plain-Russian summary
  const spotVsFuturesVerdict = useMemo(() => {
    const spotNet = spotBuy5m - spotSell5m;
    const futNet = futBuy5m - futSell5m;
    if (futNet < 0 && spotNet > 0) {
      return {
        text: 'На фьючерсах продают, но на споте выкупают просадку — возможен скорый отскок вверх',
        color: '#0ECB81'
      };
    }
    if (futNet > 0 && spotNet < 0) {
      return {
        text: 'На фьючерсах разгоняют вверх с плечом, но на споте фиксируют — рост может выдохнуться',
        color: '#F7A600'
      };
    }
    if (futNet > 0 && spotNet > 0) {
      return {
        text: 'Покупают и на реальном споте, и на фьючерсах — сильный реальный спрос',
        color: '#0ECB81'
      };
    }
    if (futNet < 0 && spotNet < 0) {
      return {
        text: 'Продают и на споте, и на фьючерсах — сильное давление продавцов',
        color: '#F6465D'
      };
    }
    return {
      text: 'Сделки выровнялись — рынок накапливает силы перед новым движением',
      color: '#848E9C'
    };
  }, [spotBuy5m, spotSell5m, futBuy5m, futSell5m]);

  // Ruler % measurement summary (Point A -> Point B + 20x / 50x / 100x PnL)
  const rulerMeasurement = useMemo(() => {
    if (!rulerPointA || !rulerPointB) return null;
    const diffUsd = rulerPointB.price - rulerPointA.price;
    const diffPct = (diffUsd / rulerPointA.price) * 100;
    const dep = Math.max(1, parseFloat(depositUsd) || 50);
    const pnl20xPct = diffPct * 20;
    const pnl50xPct = diffPct * 50;
    const pnl100xPct = diffPct * 100;
    const pnl20xUsd = dep * (pnl20xPct / 100);
    const pnl50xUsd = dep * (pnl50xPct / 100);
    const pnl100xUsd = dep * (pnl100xPct / 100);
    return {
      diffUsd,
      diffPct,
      pnl20xPct,
      pnl50xPct,
      pnl100xPct,
      pnl20xUsd,
      pnl50xUsd,
      pnl100xUsd,
      isPositive: diffUsd >= 0
    };
  }, [rulerPointA, rulerPointB, depositUsd]);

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

  // Macro Ticker Tape items
  const macroItems: MacroTickerItem[] = useMemo(
    () => [
      {
        symbol: 'BTC/USDT',
        priceStr: lastPrice > 0 ? `$${lastPrice.toLocaleString('en-US', { maximumFractionDigits: 1 })}` : '$97,450',
        pct: pct24h
      },
      {
        symbol: 'ETH/USDT',
        priceStr: `$${ethTicker.price.toLocaleString('en-US', { maximumFractionDigits: 1 })}`,
        pct: ethTicker.pct
      },
      {
        symbol: 'SOL/USDT',
        priceStr: `$${solTicker.price.toLocaleString('en-US', { maximumFractionDigits: 2 })}`,
        pct: solTicker.pct
      },
      { symbol: 'NASDAQ 100', priceStr: '21,440.5', pct: 0.64 },
      { symbol: 'S&P 500', priceStr: '6,032.2', pct: 0.38 },
      { symbol: 'DXY (Индекс $)', priceStr: '106.18', pct: -0.21 }
    ],
    [lastPrice, pct24h, ethTicker, solTicker]
  );

  const isFullyOnline = futuresConnected && spotConnected;

  return (
    <div
      style={{
        minHeight: '100vh',
        backgroundColor: '#0B0E11',
        color: '#EAECEF',
        zoom: isLargeScale ? 1.12 : 1
      }}
    >
      {/* 1. Sticky Top Header */}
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
        <div style={{ display: 'flex', alignItems: 'center', gap: '10px', flexWrap: 'wrap' }}>
          <img
            src={iconSrc}
            alt="Tsundere BTC"
            style={{
              width: 38,
              height: 38,
              borderRadius: '50%',
              objectFit: 'cover',
              border: '1.5px solid #F7A600',
              flexShrink: 0
            }}
          />
          <div>
            <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
              <span style={{ fontWeight: 800, fontSize: 16, color: '#F7A600' }}>Tsundere BTC</span>
              <span
                style={{
                  fontFamily: 'monospace',
                  fontWeight: 800,
                  fontSize: 22,
                  color: lastPrice >= prevPrice ? '#0ECB81' : '#F6465D'
                }}
              >
                {lastPrice > 0
                  ? `$${lastPrice.toLocaleString('en-US', {
                      minimumFractionDigits: 1,
                      maximumFractionDigits: 1
                    })}`
                  : 'Подключение…'}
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

            {/* Dual Bybit Connection Status (Фьючерсы • Спот) + Fear & Greed + OI + Funding */}
            <div
              style={{
                fontSize: 12,
                color: '#848E9C',
                display: 'flex',
                flexWrap: 'wrap',
                alignItems: 'center',
                gap: 8,
                marginTop: 3
              }}
            >
              <button
                onClick={() => setWsReconnectNonce((n) => n + 1)}
                title="Нажмите для переподключения сокетов Bybit"
                style={{
                  display: 'inline-flex',
                  alignItems: 'center',
                  gap: 6,
                  padding: '2px 8px',
                  borderRadius: 6,
                  backgroundColor: '#0B0E11',
                  border: '1px solid #232A35',
                  color: '#EAECEF',
                  fontSize: 12,
                  cursor: 'pointer'
                }}
              >
                <span
                  style={{
                    width: 8,
                    height: 8,
                    borderRadius: '50%',
                    backgroundColor: isFullyOnline ? '#0ECB81' : '#F7A600'
                  }}
                />
                <span>{isFullyOnline ? 'Bybit Онлайн' : 'Связь Bybit'}</span>
                <span>•</span>
                <span style={{ display: 'inline-flex', alignItems: 'center', gap: 3 }}>
                  <span
                    style={{
                      width: 6,
                      height: 6,
                      borderRadius: '50%',
                      backgroundColor: futuresConnected ? '#0ECB81' : '#F6465D'
                    }}
                  />
                  Ф
                </span>
                <span>•</span>
                <span style={{ display: 'inline-flex', alignItems: 'center', gap: 3 }}>
                  <span
                    style={{
                      width: 6,
                      height: 6,
                      borderRadius: '50%',
                      backgroundColor: spotConnected ? '#0ECB81' : '#F6465D'
                    }}
                  />
                  С
                </span>
              </button>

              <span
                style={{
                  padding: '2px 8px',
                  borderRadius: 6,
                  backgroundColor: '#0B0E11',
                  border: '1px solid #232A35'
                }}
              >
                Страх/Жадн.: <strong style={{ color: '#F7A600' }}>{fngValue}</strong> ({fngLabel})
              </span>

              {openInterestB > 0 && (
                <span>
                  OI: <strong style={{ color: '#F7A600' }}>${openInterestB.toFixed(2)}B</strong>
                </span>
              )}
              <span>
                Фандинг: <strong style={{ color: '#EAECEF' }}>{fundingRatePct.toFixed(4)}%</strong>
              </span>
            </div>
          </div>
        </div>

        <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
          {/* UI Scale Toggle: Масштаб: Обычный / Крупный */}
          <button
            onClick={() => {
              const next = !isLargeScale;
              setIsLargeScale(next);
              localStorage.setItem('tsundere_ui_scale', next ? 'large' : 'normal');
            }}
            style={{
              height: 38,
              padding: '0 11px',
              borderRadius: 8,
              border: isLargeScale ? '1px solid #F7A600' : '1px solid #232A35',
              backgroundColor: isLargeScale ? 'rgba(247,166,0,0.18)' : '#0B0E11',
              color: isLargeScale ? '#F7A600' : '#EAECEF',
              fontWeight: 700,
              fontSize: 13,
              cursor: 'pointer'
            }}
          >
            Масштаб: {isLargeScale ? 'Крупный' : 'Обычный'}
          </button>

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

      {/* 2. Macro Ticker Tape (Бегущая полоса котировок: BTC, ETH, SOL, NASDAQ, S&P 500, DXY) */}
      <div
        style={{
          backgroundColor: '#0E1217',
          borderBottom: '1px solid #232A35',
          padding: '6px 14px',
          display: 'flex',
          alignItems: 'center',
          gap: '16px',
          overflowX: 'auto',
          whiteSpace: 'nowrap',
          fontSize: 13
        }}
      >
        <span style={{ color: '#848E9C', fontWeight: 700, fontSize: 12 }}>МАКРО-РЫНОК:</span>
        {macroItems.map((item) => (
          <div
            key={item.symbol}
            style={{
              display: 'inline-flex',
              alignItems: 'center',
              gap: 6,
              padding: '2px 8px',
              borderRadius: 5,
              backgroundColor: '#14181F',
              border: '1px solid #232A35'
            }}
          >
            <span style={{ fontWeight: 700, color: '#EAECEF' }}>{item.symbol}</span>
            <span style={{ fontFamily: 'monospace', color: '#EAECEF' }}>{item.priceStr}</span>
            <span
              style={{
                fontFamily: 'monospace',
                fontWeight: 700,
                color: item.pct >= 0 ? '#0ECB81' : '#F6465D'
              }}
            >
              {item.pct >= 0 ? '+' : ''}
              {item.pct.toFixed(2)}%
            </span>
          </div>
        ))}
      </div>

      {/* 3. Navigation Tabs */}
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

      {/* 4. Main Viewport */}
      <main style={{ padding: 14, maxWidth: 1440, margin: '0 auto' }}>
        {/* TAB 1: CHART + ORDERBOOK WALLS + SPOT VS FUTURES + LIQUIDATIONS */}
        <div style={{ display: activeTab === 'chart' ? 'block' : 'none' }}>
          <div
            style={{
              backgroundColor: '#14181F',
              border: '1px solid #232A35',
              borderRadius: 10,
              padding: 12,
              marginBottom: 12,
              overflow: 'hidden'
            }}
          >
            {/* Top Chart Toolbar: Timeframes + Candles/Line + Price Line + % Ruler + Zoom -/+ + Liquidation Legend */}
            <div
              style={{
                display: 'flex',
                flexWrap: 'wrap',
                justifyContent: 'space-between',
                alignItems: 'center',
                gap: 8,
                marginBottom: 10
              }}
            >
              {/* Timeframe Pills */}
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

              {/* Chart Mode + Tools + Zoom Controls */}
              <div style={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', gap: 6 }}>
                <button
                  onClick={() => setChartType('candles')}
                  style={{
                    padding: '6px 11px',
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
                    padding: '6px 11px',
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

                {/* Кнопка «Линия уровня» (вкл/выкл) */}
                <button
                  onClick={() => {
                    const next = !levelToolActive;
                    setLevelToolActive(next);
                    if (next) setRulerToolActive(false);
                  }}
                  style={{
                    padding: '6px 11px',
                    borderRadius: 6,
                    border: levelToolActive ? '1px solid #F7A600' : '1px solid #232A35',
                    backgroundColor: levelToolActive ? 'rgba(247,166,0,0.22)' : '#0B0E11',
                    color: levelToolActive ? '#F7A600' : '#EAECEF',
                    fontWeight: 700,
                    cursor: 'pointer'
                  }}
                >
                  Линия уровня {levelToolActive ? '●' : ''}
                </button>

                {savedLevels.length > 0 && (
                  <button
                    onClick={clearAllPriceLines}
                    style={{
                      padding: '6px 10px',
                      borderRadius: 6,
                      border: '1px solid #F6465D',
                      backgroundColor: 'rgba(246,70,93,0.14)',
                      color: '#F6465D',
                      fontWeight: 700,
                      display: 'inline-flex',
                      alignItems: 'center',
                      gap: 4,
                      cursor: 'pointer'
                    }}
                  >
                    <Trash2 size={14} /> Очистить уровни ({savedLevels.length})
                  </button>
                )}

                {/* Кнопка «Линейка %» (вкл/выкл) */}
                <button
                  onClick={() => {
                    const next = !rulerToolActive;
                    setRulerToolActive(next);
                    if (next) {
                      setLevelToolActive(false);
                    } else {
                      setRulerPointA(null);
                      setRulerPointB(null);
                    }
                  }}
                  style={{
                    padding: '6px 11px',
                    borderRadius: 6,
                    border: rulerToolActive ? '1px solid #F7A600' : '1px solid #232A35',
                    backgroundColor: rulerToolActive ? 'rgba(247,166,0,0.22)' : '#0B0E11',
                    color: rulerToolActive ? '#F7A600' : '#EAECEF',
                    fontWeight: 700,
                    display: 'inline-flex',
                    alignItems: 'center',
                    gap: 5,
                    cursor: 'pointer'
                  }}
                >
                  <Ruler size={14} /> Линейка % {rulerToolActive ? '●' : ''}
                </button>

                {/* Кнопки масштаба «−» / «+» / «Авто» */}
                <div style={{ display: 'inline-flex', gap: 4 }}>
                  <button
                    onClick={() => handleChartZoom('out')}
                    title="Уменьшить масштаб свечей"
                    style={{
                      width: 32,
                      height: 32,
                      borderRadius: 6,
                      border: '1px solid #232A35',
                      backgroundColor: '#0B0E11',
                      color: '#EAECEF',
                      display: 'inline-flex',
                      alignItems: 'center',
                      justifyContent: 'center',
                      cursor: 'pointer'
                    }}
                  >
                    <Minus size={15} />
                  </button>
                  <button
                    onClick={() => handleChartZoom('in')}
                    title="Увеличить масштаб свечей"
                    style={{
                      width: 32,
                      height: 32,
                      borderRadius: 6,
                      border: '1px solid #232A35',
                      backgroundColor: '#0B0E11',
                      color: '#EAECEF',
                      display: 'inline-flex',
                      alignItems: 'center',
                      justifyContent: 'center',
                      cursor: 'pointer'
                    }}
                  >
                    <Plus size={15} />
                  </button>
                  <button
                    onClick={() => handleChartZoom('reset')}
                    style={{
                      padding: '0 10px',
                      height: 32,
                      borderRadius: 6,
                      border: '1px solid #232A35',
                      backgroundColor: '#0B0E11',
                      color: '#848E9C',
                      fontSize: 12,
                      fontWeight: 700,
                      cursor: 'pointer'
                    }}
                  >
                    Авто
                  </button>
                </div>
              </div>
            </div>

            {/* Sub-bar: Liquidation Legend & Active Tool Hints */}
            <div
              style={{
                display: 'flex',
                flexWrap: 'wrap',
                justifyContent: 'space-between',
                alignItems: 'center',
                gap: 10,
                marginBottom: 8,
                fontSize: 13
              }}
            >
              <div style={{ display: 'flex', alignItems: 'center', gap: 14 }}>
                <span style={{ display: 'inline-flex', alignItems: 'center', gap: 5, color: '#F6465D', fontWeight: 600 }}>
                  <span>●</span> Выбили рост
                </span>
                <span style={{ display: 'inline-flex', alignItems: 'center', gap: 5, color: '#0ECB81', fontWeight: 600 }}>
                  <span>●</span> Выбили падение
                </span>
              </div>

              {levelToolActive && (
                <div style={{ color: '#F7A600', fontWeight: 600 }}>
                  Нажмите в любом месте графика, чтобы поставить жёлтый уровень цены
                </div>
              )}
              {rulerToolActive && !rulerPointA && (
                <div style={{ color: '#F7A600', fontWeight: 600 }}>
                  Линейка %: кликните первую точку (А) на графике
                </div>
              )}
              {rulerToolActive && rulerPointA && !rulerPointB && (
                <div style={{ color: '#F7A600', fontWeight: 600 }}>
                  Точка А (${rulerPointA.price.toFixed(1)}) выбрана — кликните вторую точку (Б) для расчёта % и плеч
                </div>
              )}
            </div>

            {/* Ruler % Result Banner with 20x / 50x / 100x PnL */}
            {rulerMeasurement && rulerPointA && rulerPointB && (
              <div
                style={{
                  marginBottom: 10,
                  padding: '10px 14px',
                  borderRadius: 8,
                  backgroundColor: rulerMeasurement.isPositive
                    ? 'rgba(14,203,129,0.14)'
                    : 'rgba(246,70,93,0.14)',
                  border: `1px solid ${rulerMeasurement.isPositive ? '#0ECB81' : '#F6465D'}`,
                  display: 'flex',
                  flexWrap: 'wrap',
                  alignItems: 'center',
                  justifyContent: 'space-between',
                  gap: 10,
                  fontSize: 13
                }}
              >
                <div>
                  <strong style={{ color: '#F7A600' }}>Линейка диапазона:</strong>{' '}
                  <span style={{ fontFamily: 'monospace' }}>
                    ${rulerPointA.price.toFixed(1)} → ${rulerPointB.price.toFixed(1)}
                  </span>{' '}
                  ({' '}
                  <strong
                    style={{
                      fontFamily: 'monospace',
                      color: rulerMeasurement.isPositive ? '#0ECB81' : '#F6465D'
                    }}
                  >
                    {rulerMeasurement.diffUsd >= 0 ? '+' : ''}${rulerMeasurement.diffUsd.toFixed(1)} /{' '}
                    {rulerMeasurement.diffPct >= 0 ? '+' : ''}
                    {rulerMeasurement.diffPct.toFixed(2)}%
                  </strong>{' '}
                  )
                </div>

                <div style={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', gap: 12, fontFamily: 'monospace' }}>
                  <span>
                    <strong>20x:</strong>{' '}
                    <span style={{ color: rulerMeasurement.isPositive ? '#0ECB81' : '#F6465D', fontWeight: 700 }}>
                      {rulerMeasurement.pnl20xPct >= 0 ? '+' : ''}
                      {rulerMeasurement.pnl20xPct.toFixed(1)}% ({rulerMeasurement.pnl20xUsd >= 0 ? '+' : ''}$
                      {rulerMeasurement.pnl20xUsd.toFixed(1)})
                    </span>
                  </span>
                  <span>
                    <strong>50x:</strong>{' '}
                    <span style={{ color: rulerMeasurement.isPositive ? '#0ECB81' : '#F6465D', fontWeight: 700 }}>
                      {rulerMeasurement.pnl50xPct >= 0 ? '+' : ''}
                      {rulerMeasurement.pnl50xPct.toFixed(1)}% ({rulerMeasurement.pnl50xUsd >= 0 ? '+' : ''}$
                      {rulerMeasurement.pnl50xUsd.toFixed(1)})
                    </span>
                  </span>
                  <span>
                    <strong>100x:</strong>{' '}
                    <span style={{ color: rulerMeasurement.isPositive ? '#0ECB81' : '#F6465D', fontWeight: 700 }}>
                      {rulerMeasurement.pnl100xPct >= 0 ? '+' : ''}
                      {rulerMeasurement.pnl100xPct.toFixed(1)}% ({rulerMeasurement.pnl100xUsd >= 0 ? '+' : ''}$
                      {rulerMeasurement.pnl100xUsd.toFixed(1)})
                    </span>
                  </span>
                  <button
                    onClick={() => {
                      setRulerPointA(null);
                      setRulerPointB(null);
                    }}
                    style={{
                      padding: '3px 8px',
                      borderRadius: 5,
                      border: '1px solid #232A35',
                      backgroundColor: '#0B0E11',
                      color: '#EAECEF',
                      fontSize: 12,
                      cursor: 'pointer'
                    }}
                  >
                    Сбросить
                  </button>
                </div>
              </div>
            )}

            {/* Chart Container with ResizeObserver + visual Ruler overlay */}
            <div style={{ position: 'relative', width: '100%', overflow: 'hidden' }}>
              <div ref={chartContainerRef} style={{ width: '100%', height: 430 }} />
              {rulerToolActive && rulerPointA && rulerPointB && (
                <div
                  style={{
                    position: 'absolute',
                    left: Math.min(rulerPointA.x, rulerPointB.x),
                    top: Math.min(rulerPointA.y, rulerPointB.y),
                    width: Math.max(12, Math.abs(rulerPointB.x - rulerPointA.x)),
                    height: Math.max(6, Math.abs(rulerPointB.y - rulerPointA.y)),
                    backgroundColor:
                      rulerPointB.price >= rulerPointA.price
                        ? 'rgba(14,203,129,0.18)'
                        : 'rgba(246,70,93,0.18)',
                    border: `1.5px dashed ${
                      rulerPointB.price >= rulerPointA.price ? '#0ECB81' : '#F6465D'
                    }`,
                    pointerEvents: 'none',
                    zIndex: 10
                  }}
                />
              )}
            </div>
          </div>

          {/* Bottom Grid: 1) Orderbook Walls (TOP-3 Asks & TOP-3 Bids), 2) Spot vs Futures (5m balance), 3) Liquidations & Crowd Skew */}
          <div
            style={{
              display: 'grid',
              gridTemplateColumns: 'repeat(auto-fit, minmax(310px, 1fr))',
              gap: 12
            }}
          >
            {/* Card 1: TOP-3 Orderbook Walls (snapshot + delta Map) */}
            <div
              style={{
                backgroundColor: '#14181F',
                border: '1px solid #232A35',
                borderRadius: 10,
                padding: 14
              }}
            >
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 10 }}>
                <h3 style={{ margin: 0, fontSize: 16, color: '#F7A600' }}>Стены в стакане Bybit (ТОП-3)</h3>
                <span style={{ fontSize: 12, color: '#848E9C' }}>от $10 000+</span>
              </div>

              <div style={{ fontSize: 13, color: '#F6465D', fontWeight: 600, marginBottom: 6 }}>
                Крупные продажи сверху (сопротивление):
              </div>
              {askWalls.length === 0 ? (
                <div style={{ fontSize: 13, color: '#848E9C', marginBottom: 8 }}>Собираем стакан Bybit…</div>
              ) : (
                askWalls.map((w) => {
                  const maxAskUsd = Math.max(...askWalls.map((x) => x.totalUsd), 1);
                  const fillPct = Math.min(100, (w.totalUsd / maxAskUsd) * 100);
                  const distPct = lastPrice > 0 ? ((w.price - lastPrice) / lastPrice) * 100 : 0;
                  return (
                    <div
                      key={w.price}
                      style={{
                        position: 'relative',
                        marginBottom: 6,
                        padding: '6px 10px',
                        borderRadius: 6,
                        backgroundColor: '#0B0E11',
                        border: '1px solid rgba(246,70,93,0.35)',
                        overflow: 'hidden'
                      }}
                    >
                      <div
                        style={{
                          position: 'absolute',
                          right: 0,
                          top: 0,
                          bottom: 0,
                          width: `${fillPct}%`,
                          backgroundColor: 'rgba(246,70,93,0.16)'
                        }}
                      />
                      <div
                        style={{
                          position: 'relative',
                          display: 'flex',
                          justifyContent: 'space-between',
                          fontFamily: 'monospace',
                          fontSize: 13
                        }}
                      >
                        <strong style={{ color: '#F6465D' }}>
                          ${w.price.toLocaleString('en-US', { minimumFractionDigits: 1, maximumFractionDigits: 1 })}{' '}
                          <span style={{ fontSize: 11, color: '#848E9C' }}>
                            ({distPct >= 0 ? '+' : ''}
                            {distPct.toFixed(2)}%)
                          </span>
                        </strong>
                        <span>
                          {w.sizeBtc.toFixed(2)} BTC ·{' '}
                          <strong>${Math.round(w.totalUsd).toLocaleString('en-US')}</strong>
                        </span>
                      </div>
                    </div>
                  );
                })
              )}

              <div style={{ fontSize: 13, color: '#0ECB81', fontWeight: 600, margin: '10px 0 6px 0' }}>
                Крупные покупки снизу (поддержка):
              </div>
              {bidWalls.length === 0 ? (
                <div style={{ fontSize: 13, color: '#848E9C' }}>Собираем стакан Bybit…</div>
              ) : (
                bidWalls.map((w) => {
                  const maxBidUsd = Math.max(...bidWalls.map((x) => x.totalUsd), 1);
                  const fillPct = Math.min(100, (w.totalUsd / maxBidUsd) * 100);
                  const distPct = lastPrice > 0 ? ((w.price - lastPrice) / lastPrice) * 100 : 0;
                  return (
                    <div
                      key={w.price}
                      style={{
                        position: 'relative',
                        marginBottom: 6,
                        padding: '6px 10px',
                        borderRadius: 6,
                        backgroundColor: '#0B0E11',
                        border: '1px solid rgba(14,203,129,0.35)',
                        overflow: 'hidden'
                      }}
                    >
                      <div
                        style={{
                          position: 'absolute',
                          right: 0,
                          top: 0,
                          bottom: 0,
                          width: `${fillPct}%`,
                          backgroundColor: 'rgba(14,203,129,0.16)'
                        }}
                      />
                      <div
                        style={{
                          position: 'relative',
                          display: 'flex',
                          justifyContent: 'space-between',
                          fontFamily: 'monospace',
                          fontSize: 13
                        }}
                      >
                        <strong style={{ color: '#0ECB81' }}>
                          ${w.price.toLocaleString('en-US', { minimumFractionDigits: 1, maximumFractionDigits: 1 })}{' '}
                          <span style={{ fontSize: 11, color: '#848E9C' }}>
                            ({distPct.toFixed(2)}%)
                          </span>
                        </strong>
                        <span>
                          {w.sizeBtc.toFixed(2)} BTC ·{' '}
                          <strong>${Math.round(w.totalUsd).toLocaleString('en-US')}</strong>
                        </span>
                      </div>
                    </div>
                  );
                })
              )}
            </div>

            {/* Card 2: Спот vs Фьючерсы (баланс покупок за 5 мин) */}
            <div
              style={{
                backgroundColor: '#14181F',
                border: '1px solid #232A35',
                borderRadius: 10,
                padding: 14
              }}
            >
              <h3 style={{ margin: '0 0 4px 0', fontSize: 16, color: '#F7A600' }}>
                Спот vs Фьючерсы (баланс покупок за 5 мин)
              </h3>
              <div style={{ fontSize: 12, color: '#848E9C', marginBottom: 12 }}>
                Покупают ли биткоин по-настоящему без плеча или только разгоняют фьючерсами
              </div>

              {/* Spot Bar */}
              {(() => {
                const sTotal = Math.max(1, spotBuy5m + spotSell5m);
                const sBuyPct = Math.round((spotBuy5m / sTotal) * 100);
                const sNet = spotBuy5m - spotSell5m;
                return (
                  <div style={{ marginBottom: 12 }}>
                    <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: 13, marginBottom: 4 }}>
                      <span>
                        <strong>Спот</strong> (реальные покупки):
                      </span>
                      <span
                        style={{
                          fontFamily: 'monospace',
                          fontWeight: 700,
                          color: sNet >= 0 ? '#0ECB81' : '#F6465D'
                        }}
                      >
                        {sNet >= 0 ? '+' : ''}${Math.round(sNet).toLocaleString('en-US')} ({sBuyPct}% пок.)
                      </span>
                    </div>
                    <div
                      style={{
                        height: 8,
                        borderRadius: 4,
                        backgroundColor: '#F6465D',
                        overflow: 'hidden'
                      }}
                    >
                      <div
                        style={{
                          width: `${sBuyPct}%`,
                          height: '100%',
                          backgroundColor: '#0ECB81'
                        }}
                      />
                    </div>
                  </div>
                );
              })()}

              {/* Futures Bar */}
              {(() => {
                const fTotal = Math.max(1, futBuy5m + futSell5m);
                const fBuyPct = Math.round((futBuy5m / fTotal) * 100);
                const fNet = futBuy5m - futSell5m;
                return (
                  <div style={{ marginBottom: 12 }}>
                    <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: 13, marginBottom: 4 }}>
                      <span>
                        <strong>Фьючерсы</strong> (с плечом):
                      </span>
                      <span
                        style={{
                          fontFamily: 'monospace',
                          fontWeight: 700,
                          color: fNet >= 0 ? '#0ECB81' : '#F6465D'
                        }}
                      >
                        {fNet >= 0 ? '+' : ''}${Math.round(fNet).toLocaleString('en-US')} ({fBuyPct}% пок.)
                      </span>
                    </div>
                    <div
                      style={{
                        height: 8,
                        borderRadius: 4,
                        backgroundColor: '#F6465D',
                        overflow: 'hidden'
                      }}
                    >
                      <div
                        style={{
                          width: `${fBuyPct}%`,
                          height: '100%',
                          backgroundColor: '#0ECB81'
                        }}
                      />
                    </div>
                  </div>
                );
              })()}

              <div
                style={{
                  padding: '8px 10px',
                  borderRadius: 8,
                  backgroundColor: '#0B0E11',
                  border: '1px solid #232A35',
                  fontSize: 13,
                  color: spotVsFuturesVerdict.color,
                  fontWeight: 600
                }}
              >
                {spotVsFuturesVerdict.text}
              </div>
            </div>

            {/* Card 3: Кого сейчас выбивает (ликвидации 5м) + Перекос толпы */}
            <div
              style={{
                backgroundColor: '#14181F',
                border: '1px solid #232A35',
                borderRadius: 10,
                padding: 14
              }}
            >
              <h3 style={{ margin: '0 0 10px 0', fontSize: 16, color: '#F7A600' }}>
                Кого сейчас выбивает (сгорело за 5 мин)
              </h3>
              <div style={{ display: 'flex', justifyContent: 'space-between', marginBottom: 8, fontSize: 14 }}>
                <span>● Выбило ставки вверх (Лонги):</span>
                <strong style={{ color: '#F6465D', fontFamily: 'monospace' }}>
                  ${Math.round(longLiq5m).toLocaleString('en-US')}
                </strong>
              </div>
              <div style={{ display: 'flex', justifyContent: 'space-between', marginBottom: 14, fontSize: 14 }}>
                <span>● Выбило ставки вниз (Шорты):</span>
                <strong style={{ color: '#0ECB81', fontFamily: 'monospace' }}>
                  ${Math.round(shortLiq5m).toLocaleString('en-US')}
                </strong>
              </div>

              <div
                style={{
                  borderTop: '1px solid #232A35',
                  paddingTop: 10,
                  fontSize: 13
                }}
              >
                <div style={{ display: 'flex', justifyContent: 'space-between', marginBottom: 4 }}>
                  <span style={{ color: '#848E9C' }}>Перекос толпы (Фандинг):</span>
                  <strong style={{ fontFamily: 'monospace' }}>{fundingRatePct.toFixed(4)}%</strong>
                </div>
                <div style={{ color: '#848E9C', fontSize: 12 }}>
                  {fundingRatePct > 0.018
                    ? 'Толпа перегрета в лонг — возможен резкий сброс вниз.'
                    : fundingRatePct < -0.005
                      ? 'Много ставок в шорт — резкий рывок вверх может выбить шортистов.'
                      : 'Баланс ставок ровный, сильного перекоса толпы сейчас нет.'}
                </div>
              </div>
            </div>
          </div>
        </div>

        {/* TAB 2: RADAR & ALERTS (ALL INPUTS CONSTRAINED WITH box-sizing: border-box; width: 100%; min-width: 0) */}
        {activeTab === 'radar' && (
          <div style={{ display: 'grid', gap: 14 }}>
            <div style={{ backgroundColor: '#14181F', border: '1px solid #232A35', borderRadius: 10, padding: 16 }}>
              <h2 style={{ margin: '0 0 12px 0', fontSize: 18, color: '#F7A600' }}>
                Радар резких движений и фоновые тревоги
              </h2>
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
                  Тест сирены ▲
                </button>

                <button
                  onClick={() => playAlertSiren(false)}
                  style={{
                    minHeight: 42,
                    padding: '0 14px',
                    borderRadius: 8,
                    border: '1px solid #F6465D',
                    backgroundColor: '#0B0E11',
                    color: '#F6465D',
                    fontWeight: 700,
                    cursor: 'pointer'
                  }}
                >
                  Тест сирены ▼
                </button>

                <button
                  onClick={async () => {
                    if ('Notification' in window) {
                      const p = await Notification.requestPermission();
                      if (p === 'granted') {
                        triggerSystemNotification(
                          'Tsundere BTC · Тест пуша',
                          'Уведомления с иконкой ./icon.png работают!'
                        );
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

              {/* 4 Trigger Cards with strict box-sizing: border-box and minWidth: 0 so inputs NEVER overflow */}
              <div
                style={{
                  display: 'grid',
                  gridTemplateColumns: 'repeat(auto-fit, minmax(230px, 1fr))',
                  gap: 10
                }}
              >
                <div
                  style={{
                    minWidth: 0,
                    overflow: 'hidden',
                    backgroundColor: '#0B0E11',
                    border: '1px solid #232A35',
                    borderRadius: 8,
                    padding: 12
                  }}
                >
                  <label
                    style={{
                      display: 'flex',
                      justifyContent: 'space-between',
                      alignItems: 'center',
                      fontWeight: 700,
                      marginBottom: 8,
                      fontSize: 14
                    }}
                  >
                    <span>Быстрый импульс (1 мин, %)</span>
                    <input
                      type="checkbox"
                      checked={tr1mOn}
                      onChange={(e) => setTr1mOn(e.target.checked)}
                    />
                  </label>
                  <input
                    value={tr1mPct}
                    onChange={(e) => setTr1mPct(e.target.value)}
                    style={{
                      ...INPUT_BASE_STYLE,
                      backgroundColor: '#14181F'
                    }}
                  />
                </div>

                <div
                  style={{
                    minWidth: 0,
                    overflow: 'hidden',
                    backgroundColor: '#0B0E11',
                    border: '1px solid #232A35',
                    borderRadius: 8,
                    padding: 12
                  }}
                >
                  <label
                    style={{
                      display: 'flex',
                      justifyContent: 'space-between',
                      alignItems: 'center',
                      fontWeight: 700,
                      marginBottom: 8,
                      fontSize: 14
                    }}
                  >
                    <span>Новостной рывок (5 мин, %)</span>
                    <input
                      type="checkbox"
                      checked={tr5mOn}
                      onChange={(e) => setTr5mOn(e.target.checked)}
                    />
                  </label>
                  <input
                    value={tr5mPct}
                    onChange={(e) => setTr5mPct(e.target.value)}
                    style={{
                      ...INPUT_BASE_STYLE,
                      backgroundColor: '#14181F'
                    }}
                  />
                </div>

                <div
                  style={{
                    minWidth: 0,
                    overflow: 'hidden',
                    backgroundColor: '#0B0E11',
                    border: '1px solid #232A35',
                    borderRadius: 8,
                    padding: 12
                  }}
                >
                  <label
                    style={{
                      display: 'flex',
                      justifyContent: 'space-between',
                      alignItems: 'center',
                      fontWeight: 700,
                      marginBottom: 8,
                      fontSize: 14
                    }}
                  >
                    <span>Сильный пролив/памп (15м, %)</span>
                    <input
                      type="checkbox"
                      checked={tr15mOn}
                      onChange={(e) => setTr15mOn(e.target.checked)}
                    />
                  </label>
                  <input
                    value={tr15mPct}
                    onChange={(e) => setTr15mPct(e.target.value)}
                    style={{
                      ...INPUT_BASE_STYLE,
                      backgroundColor: '#14181F'
                    }}
                  />
                </div>

                <div
                  style={{
                    minWidth: 0,
                    overflow: 'hidden',
                    backgroundColor: '#0B0E11',
                    border: '1px solid #232A35',
                    borderRadius: 8,
                    padding: 12
                  }}
                >
                  <label
                    style={{
                      display: 'flex',
                      justifyContent: 'space-between',
                      alignItems: 'center',
                      fontWeight: 700,
                      marginBottom: 8,
                      fontSize: 14
                    }}
                  >
                    <span>Смыв ликвидаций (1 мин, $)</span>
                    <input
                      type="checkbox"
                      checked={trLiqOn}
                      onChange={(e) => setTrLiqOn(e.target.checked)}
                    />
                  </label>
                  <input
                    value={trLiqUsd}
                    onChange={(e) => setTrLiqUsd(e.target.value)}
                    style={{
                      ...INPUT_BASE_STYLE,
                      backgroundColor: '#14181F'
                    }}
                  />
                </div>
              </div>
            </div>

            {/* Telegram Alert Forwarding with constrained inputs */}
            <div style={{ backgroundColor: '#14181F', border: '1px solid #232A35', borderRadius: 10, padding: 16 }}>
              <h3 style={{ margin: '0 0 10px 0', fontSize: 16, color: '#F7A600' }}>
                Дублировать тревоги в Telegram
              </h3>
              <div
                style={{
                  display: 'grid',
                  gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))',
                  gap: 10,
                  marginBottom: 10
                }}
              >
                <div style={{ minWidth: 0 }}>
                  <input
                    placeholder="Bot Token (123456:AAH...)"
                    value={tgToken}
                    onChange={(e) => {
                      setTgToken(e.target.value);
                      localStorage.setItem('tsundere_tg_token', e.target.value);
                    }}
                    style={INPUT_BASE_STYLE}
                  />
                </div>
                <div style={{ minWidth: 0 }}>
                  <input
                    placeholder="Chat ID (123456789)"
                    value={tgChatId}
                    onChange={(e) => {
                      setTgChatId(e.target.value);
                      localStorage.setItem('tsundere_tg_chat', e.target.value);
                    }}
                    style={INPUT_BASE_STYLE}
                  />
                </div>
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
                  style={{
                    height: 42,
                    width: '100%',
                    minWidth: 0,
                    backgroundColor: '#F7A600',
                    color: '#0B0E11',
                    fontWeight: 800,
                    border: 'none',
                    borderRadius: 8,
                    cursor: 'pointer'
                  }}
                >
                  Тест в Telegram
                </button>
              </div>
              {tgStatus && <div style={{ fontSize: 13, color: '#0ECB81' }}>{tgStatus}</div>}
            </div>

            {/* Alert History */}
            <div style={{ backgroundColor: '#14181F', border: '1px solid #232A35', borderRadius: 10, padding: 16 }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 10 }}>
                <h3 style={{ margin: 0, fontSize: 16 }}>Журнал срабатываний радара</h3>
                {radarHistory.length > 0 && (
                  <button
                    onClick={() => setRadarHistory([])}
                    style={{
                      padding: '4px 10px',
                      borderRadius: 6,
                      border: '1px solid #232A35',
                      backgroundColor: '#0B0E11',
                      color: '#848E9C',
                      fontSize: 12,
                      cursor: 'pointer'
                    }}
                  >
                    Очистить
                  </button>
                )}
              </div>
              {radarHistory.length === 0 ? (
                <div style={{ color: '#848E9C', fontSize: 14 }}>
                  Пока тревог не было. Радар следит за ценой каждую секунду в фоне.
                </div>
              ) : (
                radarHistory.map((item) => (
                  <div
                    key={item.id}
                    style={{
                      padding: '8px 0',
                      borderBottom: '1px solid #232A35',
                      display: 'flex',
                      justifyContent: 'space-between'
                    }}
                  >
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

        {/* TAB 3: NEWS & AI (WITH <select> MODEL DROPDOWN + MANUAL CHECKBOX, MANUAL URGENT NEWS INPUT, AND VISIBLE NEWS FEED) */}
        {activeTab === 'ai' && (
          <div style={{ display: 'grid', gap: 14 }}>
            <div style={{ backgroundColor: '#14181F', border: '1px solid #232A35', borderRadius: 10, padding: 16 }}>
              <div style={{ display: 'flex', alignItems: 'center', gap: 12, marginBottom: 14 }}>
                <img
                  src={mascotSrc}
                  alt="Tsundere BTC Mascot"
                  style={{
                    width: 54,
                    height: 54,
                    borderRadius: 12,
                    objectFit: 'cover',
                    border: '1.5px solid #F7A600'
                  }}
                />
                <div>
                  <h2 style={{ margin: 0, fontSize: 18, color: '#F7A600' }}>
                    Tsundere BTC · ИИ-аналитик и новости
                  </h2>
                  <div style={{ fontSize: 13, color: '#848E9C' }}>
                    Поддержка Gemini, OpenAI (ChatGPT), DeepSeek, Claude и GigaChat / OpenRouter
                  </div>
                </div>
              </div>

              {/* Multi-provider settings with standard <select> + checkbox «Вписать вручную» */}
              <div
                style={{
                  display: 'grid',
                  gridTemplateColumns: 'repeat(auto-fit, minmax(230px, 1fr))',
                  gap: 10,
                  marginBottom: 12
                }}
              >
                <div style={{ minWidth: 0 }}>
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
                        localStorage.setItem('tsundere_ai_model', opt.defaultModels[0]);
                      }
                    }}
                    style={INPUT_BASE_STYLE}
                  >
                    {AI_PROVIDER_OPTIONS.map((p) => (
                      <option key={p.id} value={p.id}>
                        {p.displayName}
                      </option>
                    ))}
                  </select>
                </div>

                <div style={{ minWidth: 0 }}>
                  <div style={{ fontSize: 13, color: '#848E9C', marginBottom: 4 }}>
                    API-ключ / Bearer-токен
                  </div>
                  <input
                    type="password"
                    placeholder="AIza... / sk-..."
                    value={aiKey}
                    onChange={(e) => {
                      setAiKey(e.target.value);
                      localStorage.setItem('tsundere_ai_key', e.target.value);
                    }}
                    style={INPUT_BASE_STYLE}
                  />
                </div>

                <div style={{ minWidth: 0 }}>
                  <div
                    style={{
                      display: 'flex',
                      justifyContent: 'space-between',
                      alignItems: 'center',
                      fontSize: 13,
                      color: '#848E9C',
                      marginBottom: 4
                    }}
                  >
                    <span>Модель ({availableModels.length} шт.)</span>
                    <label
                      style={{
                        display: 'inline-flex',
                        alignItems: 'center',
                        gap: 5,
                        cursor: 'pointer',
                        color: manualModelMode ? '#F7A600' : '#848E9C',
                        fontSize: 12
                      }}
                    >
                      <input
                        type="checkbox"
                        checked={manualModelMode}
                        onChange={(e) => setManualModelMode(e.target.checked)}
                      />
                      Вписать вручную
                    </label>
                  </div>

                  {manualModelMode ? (
                    <input
                      placeholder="Введите ID модели вручную (напр. gemini-2.5-flash)"
                      value={aiModel}
                      onChange={(e) => {
                        setAiModel(e.target.value);
                        localStorage.setItem('tsundere_ai_model', e.target.value);
                      }}
                      style={INPUT_BASE_STYLE}
                    />
                  ) : (
                    <select
                      value={availableModels.includes(aiModel) ? aiModel : availableModels[0] || aiModel}
                      onChange={(e) => {
                        setAiModel(e.target.value);
                        localStorage.setItem('tsundere_ai_model', e.target.value);
                      }}
                      style={INPUT_BASE_STYLE}
                    >
                      {availableModels.map((m) => (
                        <option key={m} value={m}>
                          {m}
                        </option>
                      ))}
                    </select>
                  )}
                </div>
              </div>

              {aiProvider === 'gigachat_custom' && (
                <div style={{ marginBottom: 12 }}>
                  <div style={{ fontSize: 13, color: '#848E9C', marginBottom: 4 }}>
                    Base URL (прокси GigaChat / OpenRouter / LM Studio)
                  </div>
                  <input
                    value={customBaseUrl}
                    onChange={(e) => {
                      setCustomBaseUrl(e.target.value);
                      localStorage.setItem('tsundere_ai_base_url', e.target.value);
                    }}
                    style={INPUT_BASE_STYLE}
                  />
                  <div style={{ fontSize: 12, color: '#F7A600', marginTop: 4 }}>
                    Для GigaChat из-за ограничений браузера (CORS и OAuth) укажите свой прокси-URL или готовый Bearer-токен
                  </div>
                </div>
              )}

              {/* Optional Manual Urgent News Input */}
              <div style={{ marginBottom: 12 }}>
                <div style={{ fontSize: 13, color: '#848E9C', marginBottom: 4 }}>
                  Вставить срочную новость вручную (необязательно — пост из Telegram или X для учёта в анализе)
                </div>
                <textarea
                  rows={2}
                  placeholder="Скопируйте сюда срочную новость или твит ФРС / Трампа / SEC, чтобы ИИ учёл её вместе с графиком…"
                  value={manualNewsInput}
                  onChange={(e) => setManualNewsInput(e.target.value)}
                  style={{
                    ...INPUT_BASE_STYLE,
                    height: 'auto',
                    padding: '10px 12px',
                    resize: 'vertical'
                  }}
                />
              </div>

              <div style={{ display: 'flex', flexWrap: 'wrap', gap: 10, alignItems: 'center' }}>
                <button
                  onClick={handleLoadModels}
                  disabled={isLoadingModels}
                  style={{
                    minHeight: 42,
                    padding: '0 14px',
                    borderRadius: 8,
                    border: '1px solid #F7A600',
                    backgroundColor: '#0B0E11',
                    color: '#F7A600',
                    fontWeight: 700,
                    cursor: 'pointer',
                    display: 'inline-flex',
                    alignItems: 'center',
                    gap: 6
                  }}
                >
                  <RefreshCw size={15} /> {isLoadingModels ? 'Загрузка…' : 'Загрузить модели'}
                </button>
                <button
                  onClick={handleTestAi}
                  style={{
                    minHeight: 42,
                    padding: '0 14px',
                    borderRadius: 8,
                    border: '1px solid #F7A600',
                    backgroundColor: 'rgba(247,166,0,0.15)',
                    color: '#F7A600',
                    fontWeight: 700,
                    cursor: 'pointer'
                  }}
                >
                  Тест выбранного ИИ
                </button>
                <button
                  onClick={handleRunDeepAnalysis}
                  disabled={aiAnalyzing}
                  style={{
                    minHeight: 42,
                    padding: '0 18px',
                    borderRadius: 8,
                    border: 'none',
                    backgroundColor: '#F7A600',
                    color: '#0B0E11',
                    fontWeight: 800,
                    cursor: 'pointer'
                  }}
                >
                  {aiAnalyzing ? 'Анализируем рынок…' : 'Глубокий ИИ-анализ'}
                </button>
                <button
                  onClick={refreshNewsFeed}
                  disabled={isLoadingNews}
                  style={{
                    minHeight: 42,
                    padding: '0 14px',
                    borderRadius: 8,
                    border: '1px solid #232A35',
                    backgroundColor: '#0B0E11',
                    color: '#EAECEF',
                    fontWeight: 700,
                    cursor: 'pointer',
                    display: 'inline-flex',
                    alignItems: 'center',
                    gap: 6
                  }}
                >
                  <RefreshCw size={15} /> {isLoadingNews ? 'Обновляем…' : 'Обновить новости'}
                </button>
                {aiTestMsg && <span style={{ fontSize: 13, color: '#0ECB81' }}>{aiTestMsg}</span>}
              </div>

              {aiAnalysisResult && (
                <div
                  style={{
                    marginTop: 14,
                    backgroundColor: '#0B0E11',
                    border: '1px solid #F7A600',
                    borderRadius: 10,
                    padding: 14,
                    display: 'flex',
                    gap: 12
                  }}
                >
                  <img
                    src={mascotSrc}
                    alt="Tsundere BTC Analyst"
                    style={{
                      width: 48,
                      height: 48,
                      borderRadius: '50%',
                      objectFit: 'cover',
                      border: '1.5px solid #F7A600',
                      flexShrink: 0
                    }}
                  />
                  <div style={{ whiteSpace: 'pre-wrap', lineHeight: 1.55, fontSize: 15 }}>
                    {aiAnalysisResult}
                  </div>
                </div>
              )}
            </div>

            {/* Interactive Market Chat with ./mascot.png Avatar */}
            <div style={{ backgroundColor: '#14181F', border: '1px solid #232A35', borderRadius: 10, padding: 16 }}>
              <h3
                style={{
                  margin: '0 0 10px 0',
                  fontSize: 16,
                  display: 'flex',
                  alignItems: 'center',
                  gap: 8
                }}
              >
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
                    style={{
                      padding: '7px 12px',
                      borderRadius: 8,
                      border: '1px solid rgba(247,166,0,0.45)',
                      backgroundColor: '#0B0E11',
                      color: '#F7A600',
                      fontSize: 13,
                      cursor: 'pointer'
                    }}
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
                        style={{
                          width: 38,
                          height: 38,
                          borderRadius: '50%',
                          objectFit: 'cover',
                          border: '1.2px solid #F7A600',
                          flexShrink: 0
                        }}
                      />
                    )}
                    <div style={{ flex: 1 }}>
                      <div
                        style={{
                          fontSize: 12,
                          color: m.role === 'user' ? '#F7A600' : '#0ECB81',
                          fontWeight: 700,
                          marginBottom: 4
                        }}
                      >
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
                  style={{ ...INPUT_BASE_STYLE, flex: 1, height: 44 }}
                />
                <button
                  onClick={() => handleSendChat(chatInput)}
                  disabled={chatLoading}
                  style={{
                    height: 44,
                    padding: '0 18px',
                    borderRadius: 8,
                    border: 'none',
                    backgroundColor: '#F7A600',
                    color: '#0B0E11',
                    fontWeight: 800,
                    cursor: 'pointer'
                  }}
                >
                  {chatLoading ? '…' : 'Спросить'}
                </button>
              </div>
            </div>

            {/* Visible Live Crypto News Feed (CryptoCompare · CoinDesk · ForkLog) */}
            <div style={{ backgroundColor: '#14181F', border: '1px solid #232A35', borderRadius: 10, padding: 16 }}>
              <div
                style={{
                  display: 'flex',
                  flexWrap: 'wrap',
                  justifyContent: 'space-between',
                  alignItems: 'center',
                  gap: 10,
                  marginBottom: 12
                }}
              >
                <div>
                  <h3 style={{ margin: 0, fontSize: 16, color: '#F7A600' }}>
                    Свежие новости крипторынка (CryptoCompare · CoinDesk · ForkLog)
                  </h3>
                  <div style={{ fontSize: 12, color: '#848E9C' }}>
                    Загружено новостей: {newsList.length} шт.{' '}
                    {newsUpdatedStr ? `· Обновлено в ${newsUpdatedStr}` : ''}
                  </div>
                </div>
                <button
                  onClick={refreshNewsFeed}
                  disabled={isLoadingNews}
                  style={{
                    height: 38,
                    padding: '0 14px',
                    borderRadius: 8,
                    border: '1px solid #F7A600',
                    backgroundColor: '#0B0E11',
                    color: '#F7A600',
                    fontWeight: 700,
                    display: 'inline-flex',
                    alignItems: 'center',
                    gap: 6,
                    cursor: 'pointer'
                  }}
                >
                  <RefreshCw size={14} /> {isLoadingNews ? 'Загрузка…' : 'Обновить новости'}
                </button>
              </div>

              {newsList.length === 0 ? (
                <div style={{ color: '#848E9C', fontSize: 14 }}>
                  {isLoadingNews
                    ? 'Загружаем свежие новости из CryptoCompare, CoinDesk и ForkLog…'
                    : 'Нажмите «Обновить новости», чтобы загрузить свежие заголовки.'}
                </div>
              ) : (
                <div style={{ display: 'grid', gap: 8 }}>
                  {newsList.map((n) => (
                    <a
                      key={n.id}
                      href={n.url}
                      target="_blank"
                      rel="noreferrer"
                      style={{
                        display: 'flex',
                        justifyContent: 'space-between',
                        alignItems: 'center',
                        gap: 12,
                        padding: '10px 12px',
                        borderRadius: 8,
                        backgroundColor: '#0B0E11',
                        border: '1px solid #232A35',
                        color: '#EAECEF',
                        textDecoration: 'none'
                      }}
                    >
                      <div style={{ minWidth: 0 }}>
                        <div style={{ fontWeight: 600, fontSize: 14, marginBottom: 4 }}>{n.title}</div>
                        <div style={{ display: 'flex', alignItems: 'center', gap: 8, fontSize: 12, color: '#848E9C' }}>
                          <span
                            style={{
                              padding: '1px 6px',
                              borderRadius: 4,
                              backgroundColor: 'rgba(247,166,0,0.16)',
                              color: '#F7A600',
                              fontWeight: 700
                            }}
                          >
                            {n.source}
                          </span>
                          <span>{new Date(n.publishedAt).toLocaleTimeString()}</span>
                        </div>
                      </div>
                      <ExternalLink size={15} color="#848E9C" style={{ flexShrink: 0 }} />
                    </a>
                  ))}
                </div>
              )}
            </div>
          </div>
        )}

        {/* TAB 4: LEVERAGE & RISK */}
        {activeTab === 'risk' && (
          <div style={{ backgroundColor: '#14181F', border: '1px solid #232A35', borderRadius: 10, padding: 16 }}>
            <h2 style={{ margin: '0 0 12px 0', fontSize: 18, color: '#F7A600' }}>
              Калькулятор плеч и риска Bybit (5x – 100x)
            </h2>
            <div
              style={{
                display: 'grid',
                gridTemplateColumns: 'repeat(auto-fit, minmax(200px, 1fr))',
                gap: 10,
                marginBottom: 14
              }}
            >
              <div style={{ minWidth: 0 }}>
                <div style={{ fontSize: 13, color: '#848E9C', marginBottom: 4 }}>Депозит ($)</div>
                <input
                  value={depositUsd}
                  onChange={(e) => setDepositUsd(e.target.value)}
                  style={INPUT_BASE_STYLE}
                />
              </div>
              <div style={{ minWidth: 0 }}>
                <div style={{ fontSize: 13, color: '#848E9C', marginBottom: 4 }}>Направление</div>
                <div style={{ display: 'flex', gap: 6 }}>
                  <button
                    onClick={() => setDirection('LONG')}
                    style={{
                      flex: 1,
                      height: 42,
                      borderRadius: 8,
                      border: 'none',
                      backgroundColor: direction === 'LONG' ? '#0ECB81' : '#0B0E11',
                      color: direction === 'LONG' ? '#0B0E11' : '#EAECEF',
                      fontWeight: 800,
                      cursor: 'pointer'
                    }}
                  >
                    Лонг ▲
                  </button>
                  <button
                    onClick={() => setDirection('SHORT')}
                    style={{
                      flex: 1,
                      height: 42,
                      borderRadius: 8,
                      border: 'none',
                      backgroundColor: direction === 'SHORT' ? '#F6465D' : '#0B0E11',
                      color: direction === 'SHORT' ? '#0B0E11' : '#EAECEF',
                      fontWeight: 800,
                      cursor: 'pointer'
                    }}
                  >
                    Шорт ▼
                  </button>
                </div>
              </div>
              <div style={{ minWidth: 0 }}>
                <div style={{ fontSize: 13, color: '#848E9C', marginBottom: 4 }}>Точка входа ($)</div>
                <input
                  placeholder={lastPrice > 0 ? String(lastPrice) : '97000'}
                  value={entryPriceInput}
                  onChange={(e) => setEntryPriceInput(e.target.value)}
                  style={INPUT_BASE_STYLE}
                />
              </div>
              <div style={{ minWidth: 0 }}>
                <div style={{ fontSize: 13, color: '#848E9C', marginBottom: 4 }}>Целевая цена выхода ($)</div>
                <input
                  placeholder="Авто (+/-1.5%)"
                  value={targetPriceInput}
                  onChange={(e) => setTargetPriceInput(e.target.value)}
                  style={INPUT_BASE_STYLE}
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
                      <td style={{ padding: 10, fontFamily: 'monospace' }}>
                        ${Math.round(r.posUsd).toLocaleString('en-US')}
                      </td>
                      <td style={{ padding: 10, fontFamily: 'monospace' }}>
                        ${r.marketFee.toFixed(2)} / ${r.limitFee.toFixed(2)}
                      </td>
                      <td style={{ padding: 10, fontFamily: 'monospace', color: r.isDanger ? '#F6465D' : '#EAECEF' }}>
                        ${Math.round(r.liqPrice).toLocaleString('en-US')} ({r.distPct.toFixed(2)}%)
                      </td>
                      <td
                        style={{
                          padding: 10,
                          fontFamily: 'monospace',
                          fontWeight: 700,
                          color: r.netProfitUsd >= 0 ? '#0ECB81' : '#F6465D'
                        }}
                      >
                        {r.netProfitUsd >= 0 ? '+' : ''}${r.netProfitUsd.toFixed(2)} ({r.netProfitPct.toFixed(1)}%)
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        )}

        {/* TAB 5: GUIDE TAB (WITH ./mascot.png WELCOME CARD & FileReader -> localStorage CUSTOM UPLOADER) */}
        {activeTab === 'guide' && (
          <div style={{ display: 'grid', gap: 14 }}>
            <div
              style={{
                backgroundColor: '#14181F',
                border: '1px solid #F7A600',
                borderRadius: 12,
                padding: 16,
                display: 'flex',
                alignItems: 'center',
                gap: 16
              }}
            >
              <img
                src={mascotSrc}
                alt="Tsundere BTC Mascot"
                style={{
                  width: 82,
                  height: 82,
                  borderRadius: 14,
                  objectFit: 'cover',
                  border: '1.5px solid #F7A600',
                  flexShrink: 0
                }}
              />
              <div>
                <div
                  style={{
                    display: 'inline-block',
                    padding: '2px 8px',
                    borderRadius: 6,
                    backgroundColor: 'rgba(247,166,0,0.18)',
                    color: '#F7A600',
                    fontSize: 12,
                    fontWeight: 800,
                    marginBottom: 6
                  }}
                >
                  Tsundere BTC
                </div>
                <h2 style={{ margin: '0 0 6px 0', fontSize: 20 }}>
                  Понятный гайд по терминалу за 2 минуты
                </h2>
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
                  {
                    n: 1,
                    t: 'Подключи ИИ в «Новости и ИИ»',
                    b: 'Выбери Gemini, OpenAI, DeepSeek или Claude, нажми «Загрузить модели» и выбери модель из списка.'
                  },
                  {
                    n: 2,
                    t: 'Нажми «Глубокий ИИ-анализ»',
                    b: 'Узнай общий фон дня, картину на 5м/1ч/4ч и главные уровни поддержки и сопротивления.'
                  },
                  {
                    n: 3,
                    t: 'Открой «График» и проверь стакан',
                    b: 'Смотри 5м для общей картины и 5с/10с для точного входа, сверяясь со стенами в стакане и Спот vs Фьючерсы.'
                  },
                  {
                    n: 4,
                    t: 'Проверь «Плечи и риск»',
                    b: 'Вбей свой депозит и точку входа, чтобы заранее знать комиссию Bybit и цену полной ликвидации.'
                  }
                ].map((s) => (
                  <div
                    key={s.n}
                    style={{
                      backgroundColor: '#0B0E11',
                      border: '1px solid #232A35',
                      borderRadius: 10,
                      padding: 12
                    }}
                  >
                    <div style={{ fontWeight: 800, color: '#F7A600', marginBottom: 6 }}>
                      Шаг {s.n}: {s.t}
                    </div>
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
                'Проверил общий фон в «Новости и ИИ» и макро-ленту (NASDAQ / S&P 500 / DXY)',
                'Не захожу на самом пике резкой свечи (дождался отката)',
                'Проверил «Стены в стакане» (ТОП-3) и баланс «Спот vs Фьючерсы»',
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
                <div
                  style={{
                    backgroundColor: '#0B0E11',
                    border: '1px solid #232A35',
                    borderRadius: 10,
                    padding: 14,
                    display: 'flex',
                    alignItems: 'center',
                    gap: 12
                  }}
                >
                  <img
                    src={iconSrc}
                    alt="Icon Preview"
                    style={{
                      width: 52,
                      height: 52,
                      borderRadius: '50%',
                      objectFit: 'cover',
                      border: '1.5px solid #F7A600'
                    }}
                  />
                  <div style={{ flex: 1 }}>
                    <div style={{ fontWeight: 700, marginBottom: 6 }}>
                      Логотип шапки и уведомлений (icon.png)
                    </div>
                    <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
                      <label
                        style={{
                          padding: '6px 12px',
                          borderRadius: 6,
                          backgroundColor: '#F7A600',
                          color: '#0B0E11',
                          fontWeight: 700,
                          fontSize: 13,
                          cursor: 'pointer'
                        }}
                      >
                        Загрузить файл
                        <input
                          type="file"
                          accept="image/*"
                          onChange={(e) => handleCustomImageUpload(e, 'icon')}
                          style={{ display: 'none' }}
                        />
                      </label>
                      {customIconDataUrl && (
                        <button
                          onClick={() => {
                            localStorage.removeItem('tsundere_custom_icon');
                            setCustomIconDataUrl('');
                            setBrandingStatus('Возвращена стандартная иконка ./icon.png');
                          }}
                          style={{
                            padding: '6px 10px',
                            borderRadius: 6,
                            border: '1px solid #232A35',
                            backgroundColor: '#14181F',
                            color: '#EAECEF',
                            fontSize: 13,
                            cursor: 'pointer'
                          }}
                        >
                          Сброс
                        </button>
                      )}
                    </div>
                  </div>
                </div>

                <div
                  style={{
                    backgroundColor: '#0B0E11',
                    border: '1px solid #232A35',
                    borderRadius: 10,
                    padding: 14,
                    display: 'flex',
                    alignItems: 'center',
                    gap: 12
                  }}
                >
                  <img
                    src={mascotSrc}
                    alt="Mascot Preview"
                    style={{
                      width: 52,
                      height: 52,
                      borderRadius: 10,
                      objectFit: 'cover',
                      border: '1.5px solid #F7A600'
                    }}
                  />
                  <div style={{ flex: 1 }}>
                    <div style={{ fontWeight: 700, marginBottom: 6 }}>
                      Маскот ИИ-аналитика и гайда (mascot.png)
                    </div>
                    <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
                      <label
                        style={{
                          padding: '6px 12px',
                          borderRadius: 6,
                          backgroundColor: '#F7A600',
                          color: '#0B0E11',
                          fontWeight: 700,
                          fontSize: 13,
                          cursor: 'pointer'
                        }}
                      >
                        Загрузить файл
                        <input
                          type="file"
                          accept="image/*"
                          onChange={(e) => handleCustomImageUpload(e, 'mascot')}
                          style={{ display: 'none' }}
                        />
                      </label>
                      {customMascotDataUrl && (
                        <button
                          onClick={() => {
                            localStorage.removeItem('tsundere_custom_mascot');
                            setCustomMascotDataUrl('');
                            setBrandingStatus('Возвращён стандартный маскот ./mascot.png');
                          }}
                          style={{
                            padding: '6px 10px',
                            borderRadius: 6,
                            border: '1px solid #232A35',
                            backgroundColor: '#14181F',
                            color: '#EAECEF',
                            fontSize: 13,
                            cursor: 'pointer'
                          }}
                        >
                          Сброс
                        </button>
                      )}
                    </div>
                  </div>
                </div>
              </div>

              {brandingStatus && (
                <div style={{ marginTop: 10, fontSize: 13, color: '#0ECB81' }}>{brandingStatus}</div>
              )}
            </div>
          </div>
        )}
      </main>
    </div>
  );
}
