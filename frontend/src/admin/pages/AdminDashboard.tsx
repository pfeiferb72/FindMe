import { api } from '../../api/client';
import { BarChart, Loading, useAsync } from '../../components/ui';

interface Stats {
  users: number; activeUsers: number; blockedUsers: number; items: number; lostItems: number; qrCodes: number;
  unassignedStockCodes: number; qrScans: number; qrScansLast30Days: number; successfulReturns: number;
  openConversations: number; openReports: number;
  usersPerMonth: { month: string; count: number }[];
  conversationsPerMonth: { month: string; count: number }[];
}

const MONTHS = ['Jan', 'Feb', 'Mär', 'Apr', 'Mai', 'Jun', 'Jul', 'Aug', 'Sep', 'Okt', 'Nov', 'Dez'];

export default function AdminDashboard() {
  const stats = useAsync(() => api<Stats>('/api/admin/statistics'), []);
  if (!stats.data) return <Loading />;
  const s = stats.data;
  const tiles: [number, string][] = [
    [s.users, 'Registrierte Benutzer'], [s.items, 'Registrierte Gegenstände'], [s.qrScans, 'QR-Code-Aufrufe'],
    [s.successfulReturns, 'Erfolgreiche Rückgaben'], [s.openConversations, 'Offene Konversationen'], [s.openReports, 'Offene Missbrauchsmeldungen'],
    [s.lostItems, 'Aktuell verloren'], [s.qrScansLast30Days, 'Aufrufe (30 Tage)'], [s.unassignedStockCodes, 'Freie Vorratscodes'],
  ];
  const month = (m: string) => MONTHS[Number(m.substring(5, 7)) - 1] ?? m;
  return (
    <>
      <h1>FindMe &amp; ContactMe Administration</h1>
      <div className="grid tiles" style={{ marginBottom: 16 }}>
        {tiles.map(([n, l]) => <div className="tile" key={l}><div className="num">{n.toLocaleString('de-AT')}</div><div className="lbl">{l}</div></div>)}
      </div>
      <div className="grid two">
        <div className="card">
          <h2>Registrierte Benutzer im Zeitverlauf</h2>
          <BarChart label="Neue Benutzer pro Monat" data={s.usersPerMonth.map((d) => ({ label: month(d.month), value: d.count }))} />
        </div>
        <div className="card">
          <h2>Neue Konversationen pro Monat</h2>
          <BarChart label="Neue Konversationen pro Monat" data={s.conversationsPerMonth.map((d) => ({ label: month(d.month), value: d.count }))} />
        </div>
      </div>
      <p className="small muted">Systemmonitoring: Health- und Prometheus-Metriken über den Management-Port (siehe Betriebsanleitung).</p>
    </>
  );
}
