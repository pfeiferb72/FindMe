import { Link } from 'react-router-dom';
import { api } from '../../api/client';
import { Loading, useAsync } from '../../components/ui';
import { useI18n } from '../../lib/i18n';

interface Stats {
  items: number;
  scansTotal: number;
  scansLast30Days: number;
  conversations: number;
  openConversations: number;
  returned: number;
  perItem: { id: number; name: string; scans: number; conversations: number }[];
}

export default function StatsPage() {
  const { t } = useI18n();
  const stats = useAsync(() => api<Stats>('/api/users/me/stats'), []);
  if (!stats.data) return <Loading />;
  const s = stats.data;
  const tiles: [number, string][] = [
    [s.items, 'dash.items'], [s.scansTotal, 'stats.scansTotal'], [s.scansLast30Days, 'stats.scans30'],
    [s.conversations, 'stats.conversations'], [s.openConversations, 'stats.open'], [s.returned, 'dash.returned'],
  ];
  return (
    <>
      <h1>{t('stats.title')}</h1>
      <div className="grid tiles" style={{ marginBottom: 16 }}>
        {tiles.map(([n, k]) => <div className="tile" key={k}><div className="num">{n}</div><div className="lbl">{t(k)}</div></div>)}
      </div>
      <div className="card">
        <h2>{t('stats.perItem')}</h2>
        <div className="table-wrap">
          <table>
            <thead><tr><th>{t('item.name')}</th><th>{t('item.scans')}</th><th>{t('stats.conversations')}</th></tr></thead>
            <tbody>
              {s.perItem.map((r) => (
                <tr key={r.id}><td><Link to={`/app/items/${r.id}`}>{r.name}</Link></td><td>{r.scans}</td><td>{r.conversations}</td></tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>
    </>
  );
}
