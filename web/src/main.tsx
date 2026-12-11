import React, { FormEvent, ReactNode, useEffect, useRef, useState } from 'react';
import { createRoot } from 'react-dom/client';
import {
  Activity, BadgeCheck, BookOpen, Calculator, ChartNoAxesCombined, CircleHelp,
  ClipboardList, Coins, Copy, Download, Droplets, Eye, EyeOff, FileText, Fuel, Globe2, Leaf, LogIn, LogOut, Menu,
  Pencil, Plus, QrCode, Save, Settings2, ShieldCheck, Trash2, Trees, Users, Wallet, X,
} from 'lucide-react';
import './style.css';

type Role = 'CIDADAO' | 'EMPRESA' | 'GESTOR' | 'ENGENHARIA' | 'ADMINISTRADOR';
type Person = { id: number; name: string; role: Role };
type Account = Person & { email: string | null };
type Factor = { id: number; fuel: string; factor: number; price: number; from: string; active: boolean };
type Session = { person: Person; profiles: Person[]; fuels: Factor[] };
type Estimate = { id: number; fuel: string; liters: number; co2: number; value: number; created: string };
type Status = 'PENDENTE' | 'PAGA' | 'EXPIRADA' | 'CANCELADA';
type Payment = { id: number; code: string; expires: string; status: Status };
type HistoryRow = { estimate: Estimate; payment: Payment | null };
type Project = { id: number; name: string; active: boolean };
type Allocation = { id: number; projectId: number | null; amount: number; reversalOf: number | null; reason: string; at: string };
type ManagerData = {
  totals: { collected: number; allocated: number; available: number; payments: number; emissions: number };
  projects: Project[];
  allocations: Allocation[];
  audit: { time: string; operation: string; detail: string }[];
};
type PublicData = { collected: number; applied: number; fund: number; projects: { project: string; amount: number }[]; generalOnly: boolean };
type View = 'login' | 'calcular' | 'historico' | 'transparencia' | 'educacao' | 'gestao' | 'parametros' | 'usuarios';
const roles: Record<Role, string> = {
  CIDADAO: 'Cidadão', EMPRESA: 'Empresa', GESTOR: 'Gestor',
  ENGENHARIA: 'Engenharia', ADMINISTRADOR: 'Administrador',
};
const statuses: Record<Status, string> = { PAGA: 'Pago', PENDENTE: 'Aguardando', EXPIRADA: 'Expirado', CANCELADA: 'Cancelado' };
const defaultView: Record<Role, View> = { CIDADAO: 'calcular', EMPRESA: 'calcular', GESTOR: 'gestao', ENGENHARIA: 'parametros', ADMINISTRADOR: 'usuarios' };
const demoEmails: Record<Role, string> = {
  CIDADAO: 'cidadao@ppa.test', EMPRESA: 'empresa@ppa.test', GESTOR: 'gestor@ppa.test',
  ENGENHARIA: 'engenharia@ppa.test', ADMINISTRADOR: 'admin@ppa.test',
};
const nowYear = new Date().getFullYear();
const format = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 3 });
const currency = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' });
const formatDate = (value: string) => new Date(value.length === 10 ? value + 'T12:00:00' : value).toLocaleDateString('pt-BR');
const asNumber = (value: string) => Number(value.trim().replace(',', '.'));

async function request<T>(path: string, method = 'GET', value?: unknown): Promise<T> {
  const headers = new Headers();
  if (method !== 'GET') headers.set('X-PPA-Request', '1');
  if (value !== undefined) headers.set('Content-Type', 'application/json');
  const response = await fetch('/api' + path, {
    method, body: value === undefined ? undefined : JSON.stringify(value),
    headers,
    cache: 'no-store',
  });
  if (!response.ok) {
    if (response.status === 401 && path !== '/session/login') window.dispatchEvent(new Event('ppa-session-ended'));
    const error = await response.json().catch(() => ({}));
    throw new Error(error.detail ?? 'Não foi possível concluir a solicitação. Tente novamente.');
  }
  if (response.status === 204) return null as T;
  return response.json();
}

async function download(path: string) {
  const result = await fetch('/api' + path, { cache: 'no-store' });
  if (!result.ok) {
    if (result.status === 401) window.dispatchEvent(new Event('ppa-session-ended'));
    const error = await result.json().catch(() => ({}));
    throw new Error(error.detail ?? 'Não foi possível baixar o documento.');
  }
  const url = URL.createObjectURL(await result.blob());
  const link = document.createElement('a');
  link.href = url;
  link.download = result.headers.get('content-disposition')?.match(/filename="([^"]+)"/)?.[1] ?? 'documento.pdf';
  link.click();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}

function useAction() {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  async function run(callback: () => Promise<unknown>) {
    setBusy(true);
    setError('');
    try { await callback(); } catch (e) { setError(e instanceof Error ? e.message : 'Erro inesperado.'); }
    finally { setBusy(false); }
  }
  return { busy, error, run, setError };
}

function useData<T>(path: string) {
  const [data, setData] = useState<T>();
  const [error, setError] = useState('');
  const [revision, setRevision] = useState(0);
  useEffect(() => {
    let current = true;
    setError('');
    request<T>(path).then(value => { if (current) setData(value); })
      .catch(e => { if (current) setError(e.message); });
    return () => { current = false; };
  }, [path, revision]);
  return { data, error, reload: () => setRevision(value => value + 1) };
}

function Card({ children, className = '' }: { children: ReactNode; className?: string }) {
  return <section className={'card ' + className}>{children}</section>;
}

function Notice({ error, children }: { error?: string; children?: ReactNode }) {
  if (!error && !children) return null;
  return <div className={'notice ' + (error ? 'error' : '')} role={error ? 'alert' : 'status'}>{error || children}</div>;
}

function Field({ label, children }: { label: string; children: ReactNode }) {
  return <label className="field"><span>{label}</span>{children}</label>;
}

function Heading({ icon, title, detail }: { icon: ReactNode; title: string; detail?: string }) {
  return <header className="heading"><div className="heading-icon">{icon}</div><div><h1>{title}</h1>{detail && <p>{detail}</p>}</div></header>;
}

function Tag({ status }: { status: Status }) {
  return <span className={'tag tag-' + status.toLowerCase()}>{statuses[status]}</span>;
}

function Empty({ children }: { children: ReactNode }) {
  return <div className="empty"><ClipboardList size={21} />{children}</div>;
}

function CalculatorView({ fuels, opening, history }: { fuels: Factor[]; opening: HistoryRow | null; history: () => void }) {
  const [fuel, setFuel] = useState(opening?.estimate.fuel ?? fuels[0]?.fuel ?? '');
  const [volume, setVolume] = useState(opening ? String(opening.estimate.liters).replace('.', ',') : '');
  const [estimate, setEstimate] = useState<Estimate | null>(opening?.estimate ?? null);
  const [payment, setPayment] = useState<Payment | null>(opening?.payment ?? null);
  const [tick, setTick] = useState(Date.now());
  const [copied, setCopied] = useState(false);
  const action = useAction();
  const activeParameter = fuels.find(item => item.fuel === fuel);
  const expired = payment?.status === 'PENDENTE' && tick > Date.parse(payment.expires);
  const status = expired ? 'EXPIRADA' : payment?.status;
  const seconds = payment ? Math.max(0, Math.ceil((Date.parse(payment.expires) - tick) / 1000)) : 0;
  const stage = payment ? 3 : estimate ? 2 : 1;
  useEffect(() => {
    if (payment?.status !== 'PENDENTE') return;
    const timer = setInterval(() => setTick(Date.now()), 1000);
    return () => clearInterval(timer);
  }, [payment?.status]);
  function clear() { setEstimate(null); setPayment(null); setCopied(false); action.setError(''); }
  function calculate(event: FormEvent) {
    event.preventDefault();
    const liters = asNumber(volume);
    if (!/^\d+(?:[.,]\d{1,3})?$/.test(volume.trim()) || liters <= 0 || liters > 100000) {
      action.setError('Informe de 0,001 a 100.000 litros, com até três casas decimais.');
      return;
    }
    void action.run(async () => { setEstimate(await request('/estimates', 'POST', { fuel, liters })); });
  }
  function generate() {
    if (!estimate) return;
    void action.run(async () => {
      setTick(Date.now());
      setPayment(await request('/estimates/' + estimate.id + '/payment', 'POST'));
    });
  }
  function updatePayment(operation: string) {
    if (!payment) return;
    void action.run(async () => setPayment(await request('/payments/' + payment.id + '/' + operation, 'POST')));
  }
  return <>
    <Heading icon={<Calculator />} title="Calcular emissões" detail="Estimativa de CO₂e a partir do consumo de combustível." />
    <ol className="steps">
      {['Consumo', 'Estimativa', 'Compensação'].map((step, i) => <li key={step} className={stage >= i + 1 ? 'current' : ''}>
        <span>{stage > i + 1 ? <BadgeCheck size={17}/> : i + 1}</span>{step}
      </li>)}
    </ol>
    <Notice error={action.error} />
    <div className="calc-grid">
      <Card>
        <div className="card-title"><div className="tile-icon"><Fuel size={19}/></div><div><h2>Dados do consumo</h2><p>Tipo de combustível e volume</p></div></div>
        <form className="stack" onSubmit={calculate}>
          <fieldset disabled={action.busy || !!payment}>
            <Field label="Combustível"><select value={fuel} onChange={e => { clear(); setFuel(e.target.value); }} required>
              <option value="">Selecione um combustível</option>{fuels.map(item => <option key={item.id}>{item.fuel}</option>)}
            </select></Field>
            <Field label="Volume consumido"><div className="with-unit"><input value={volume} inputMode="decimal" placeholder="Ex.: 50,000" onChange={e => { clear(); setVolume(e.target.value); }} required /><span>litros</span></div></Field>
          </fieldset>
          {payment ? <button type="button" className="secondary" onClick={() => { clear(); setVolume(''); }}>Novo cálculo</button> :
          <button disabled={action.busy || !fuel} className="primary"><Calculator size={17}/>{action.busy ? 'Calculando…' : 'Calcular emissão'}</button>}
        </form>
        {activeParameter && <div className="parameter">
          <div><span>Fator de emissão</span><strong>{format.format(activeParameter.factor)} kg CO₂e/L</strong></div>
          <div><span>Valor de referência</span><strong>{currency.format(activeParameter.price)}/kg</strong></div>
        </div>}
      </Card>
      <Card className="result">
        <div className="card-title"><div className="tile-icon"><Activity size={19}/></div><div><h2>Estimativa de emissão</h2><p>{estimate ? estimate.fuel + ' · ' + format.format(estimate.liters) + ' L' : 'Resultado do cálculo'}</p></div></div>
        <div className="metric"><span>Emissões estimadas</span><div>{estimate ? format.format(estimate.co2) : '—'} <small>kg CO₂e</small></div></div>
        <div className="metric amount"><span>Compensação sugerida</span><div>{estimate ? currency.format(estimate.value) : '—'}</div></div>
        {payment ? <div className="result-line"><Tag status={status ?? payment.status}/>{status === 'PAGA' && <button className="link-button" onClick={history}>Ver histórico</button>}</div> :
          <button className="primary whole" disabled={!estimate || action.busy || estimate.value <= 0} onClick={generate}><QrCode size={17}/>Gerar PIX simulado</button>}
      </Card>
    </div>
    {payment && <Card className="payment-box">
      <div className="card-title"><div className="tile-icon"><QrCode size={19}/></div><div><h2>Cobrança simulada</h2><p>Referência #{payment.id}</p></div><Tag status={status ?? payment.status}/></div>
      {status === 'PENDENTE' && <div className="payment-body">
        <img src={'/api/payments/' + payment.id + '/qr'} width="146" height="146" alt="QR da cobrança de demonstração" />
        <div className="stack"><strong>Expira em {Math.floor(seconds / 60)}:{String(seconds % 60).padStart(2, '0')}</strong>
          <div className="pay-code"><code>{payment.code}</code><button className="icon-button" title="Copiar código" aria-label="Copiar código" onClick={() => void action.run(async () => { await navigator.clipboard.writeText(payment.code); setCopied(true); })}><Copy size={17}/></button></div>
          {copied && <span className="subtle" role="status">Código copiado</span>}
          <div className="actions"><button className="primary" disabled={action.busy} onClick={() => updatePayment('confirm')}><BadgeCheck size={17}/>Confirmar simulação</button><button className="secondary" disabled={action.busy} onClick={() => updatePayment('cancel')}>Cancelar cobrança</button></div>
        </div>
      </div>}
      {status === 'EXPIRADA' && <button className="primary" disabled={action.busy} onClick={generate}>Gerar novo código</button>}
      {status === 'PAGA' && <button className="primary" disabled={action.busy} onClick={() => void action.run(() => download('/payments/' + payment.id + '/receipt'))}><Download size={17}/>Baixar comprovante</button>}
    </Card>}
    <div className="info-line"><CircleHelp size={17}/><span>Compensação voluntária · Ambiente acadêmico com valores fictícios</span></div>
  </>;
}

function HistoryView({ open }: { open: (row: HistoryRow) => void }) {
  const data = useData<HistoryRow[]>('/history');
  const action = useAction();
  const [status, setStatus] = useState('');
  const [year, setYear] = useState(String(nowYear));
  const [start, setStart] = useState('');
  const [end, setEnd] = useState('');
  const [protocol, setProtocol] = useState<number>();
  const [privacy, setPrivacy] = useState(false);
  const rows = data.data?.filter(row => (!status || row.payment?.status === status ||
    (status === 'ESTIMATIVA' && !row.payment)) && (!start || row.estimate.created.slice(0, 10) >= start)
    && (!end || row.estimate.created.slice(0, 10) <= end));
  return <>
    <Heading icon={<ClipboardList />} title="Meu histórico" detail="Estimativas, pagamentos e documentos da conta de demonstração." />
    <Notice error={data.error || action.error} />
    <Card>
      <div className="section-head"><h2>Registros de consumo</h2><span className="subtle">{rows?.length ?? 0} registros</span></div>
      <div className="filters">
        <Field label="Desde"><input aria-label="Desde" type="date" value={start} onChange={e => setStart(e.target.value)}/></Field>
        <Field label="Até"><input type="date" value={end} onChange={e => setEnd(e.target.value)}/></Field>
        <Field label="Situação"><select value={status} onChange={e => setStatus(e.target.value)}><option value="">Todas</option><option value="ESTIMATIVA">Só estimativa</option>
          {Object.entries(statuses).map(([value, label]) => <option key={value} value={value}>{label}</option>)}</select></Field>
      </div>
      {!rows?.length ? <Empty>{data.data ? 'Nenhum registro no período.' : 'Carregando…'}</Empty> :
        <div className="table-wrap"><table><thead><tr><th>Data</th><th>Combustível</th><th>Emissão</th><th>Valor</th><th>Situação</th><th>Ação</th></tr></thead>
        <tbody>{rows.map(row => <tr key={row.estimate.id}><td>{formatDate(row.estimate.created)}</td>
          <td>{row.estimate.fuel} · {format.format(row.estimate.liters)} L</td><td>{format.format(row.estimate.co2)} kg</td><td>{currency.format(row.estimate.value)}</td>
          <td>{row.payment ? <Tag status={row.payment.status}/> : <span className="tag">Estimativa</span>}</td>
          <td>{row.payment?.status === 'PAGA' ? <button className="icon-button" title="Baixar comprovante" aria-label="Baixar comprovante" onClick={() => void action.run(() => download('/payments/' + row.payment?.id + '/receipt'))}><Download size={17}/></button> :
            row.payment?.status !== 'CANCELADA' && <button className="link-button" onClick={() => open(row)}>Abrir</button>}</td>
        </tr>)}</tbody></table></div>}
    </Card>
    <div className="two-grid">
      <Card><h2>Declaração anual</h2><div className="form-row">
        <Field label="Ano"><input type="number" min="2026" max={nowYear} value={year} onChange={e => setYear(e.target.value)}/></Field>
        <button className="secondary" disabled={action.busy || !year} onClick={() => void action.run(() => download('/declarations/' + year))}><Download size={17}/>Emitir PDF</button>
      </div></Card>
      <Card><h2>Privacidade</h2>{protocol ? <Notice>Protocolo de demonstração #{protocol}</Notice> :
        privacy ? <div className="actions form-row"><button className="secondary" disabled={action.busy} onClick={() => void action.run(async () => setProtocol((await request<{protocol:number}>('/privacy', 'POST')).protocol))}>Confirmar pedido simulado</button><button className="link-button" onClick={() => setPrivacy(false)}>Voltar</button></div>
          : <div className="form-row"><button className="secondary" onClick={() => setPrivacy(true)}><ShieldCheck size={17}/>Solicitar anonimização</button></div>}</Card>
    </div>
  </>;
}

function ManagerView({ session }: { session: Session }) {
  const [year, setYear] = useState('');
  const [fuel, setFuel] = useState('');
  const [payer, setPayer] = useState('');
  const [projectFilter, setProjectFilter] = useState('');
  const search = new URLSearchParams(Object.entries({ year, fuel, payer, projectId: projectFilter }).filter(([, value]) => value));
  const data = useData<ManagerData>('/manager?' + search);
  const action = useAction();
  const [project, setProject] = useState('');
  const [destination, setDestination] = useState('');
  const [amount, setAmount] = useState('');
  const [reversal, setReversal] = useState<number>();
  const [reason, setReason] = useState('');
  function submit(event: FormEvent, callback: () => Promise<unknown>) {
    event.preventDefault();
    void action.run(async () => { await callback(); data.reload(); });
  }
  const totals = data.data?.totals;
  const projects = data.data?.projects ?? [];
  const allocations = data.data?.allocations ?? [];
  function destinationName(id: number | null) { return projects.find(p => p.id === id)?.name ?? 'Fundo ambiental'; }
  return <>
    <Heading icon={<ChartNoAxesCombined/>} title="Gestão de recursos" detail="Arrecadação, projetos ambientais e destinação do saldo."/>
    <Notice error={data.error || action.error}/>
    <Card>
      <div className="section-head"><h2>Indicadores</h2><span className="subtle">Movimentação simulada</span></div>
      <div className="filters">
        <Field label="Ano"><select value={year} onChange={e => setYear(e.target.value)}><option value="">Todos</option>{[nowYear, nowYear - 1].map(y => <option key={y}>{y}</option>)}</select></Field>
        <Field label="Combustível"><select value={fuel} onChange={e => setFuel(e.target.value)}><option value="">Todos</option>{session.fuels.map(f => <option key={f.id}>{f.fuel}</option>)}</select></Field>
        <Field label="Pagador"><select value={payer} onChange={e => setPayer(e.target.value)}><option value="">Todos</option>{session.profiles.filter(p => ['CIDADAO','EMPRESA'].includes(p.role)).map(p => <option key={p.id} value={p.id}>Conta #{p.id} · {roles[p.role]}</option>)}</select></Field>
        <Field label="Projeto"><select value={projectFilter} onChange={e => setProjectFilter(e.target.value)}><option value="">Todos</option>{projects.map(p => <option value={p.id} key={p.id}>{p.name}</option>)}</select></Field>
      </div>
      <div className="stats-grid">
        <Stat icon={<Wallet />} label="Arrecadado" value={currency.format(totals?.collected ?? 0)} />
        <Stat icon={<Trees />} label="Destinado" value={currency.format(totals?.allocated ?? 0)} />
        <Stat icon={<Coins />} label="Saldo disponível geral" value={currency.format(totals?.available ?? 0)} />
      </div>
      {!!(year || fuel || payer || projectFilter) && totals?.payments === 0 && allocations.length === 0 && <p className="subtle">Nenhum registro encontrado para os filtros selecionados.</p>}
    </Card>
    <div className="two-grid">
      <Card><h2>Projetos ambientais</h2>
        <form className="form-row" onSubmit={event => submit(event, async () => {
          await request('/projects', 'POST', { name: project }); setProject('');
        })}>
          <Field label="Nome fictício do projeto"><input value={project} onChange={e => setProject(e.target.value)} maxLength={70} required placeholder="Ex.: Restauração de nascentes"/></Field>
          <button className="secondary" disabled={action.busy} title="Cadastrar projeto" aria-label="Cadastrar projeto"><Plus size={19}/></button>
        </form>
        <ul className="data-list">{projects.map(p => <li key={p.id}><span>{p.name}</span>
          <button className={'tag selectable ' + (p.active ? 'tag-paga' : '')} disabled={action.busy} title="Alternar aptidão" onClick={() => void action.run(async () => { await request('/projects/' + p.id, 'PATCH', { active: !p.active }); data.reload(); })}>{p.active ? 'Apto' : 'Inapto'}</button></li>)}</ul>
      </Card>
      <Card><h2>Destinar recursos</h2>
        <form className="stack form-row" onSubmit={event => submit(event, async () => {
          const amountValue = asNumber(amount);
          if (!/^\d+(?:[.,]\d{1,2})?$/.test(amount.trim()) || amountValue <= 0) throw new Error('Informe um valor positivo com até duas casas decimais.');
          await request('/allocations', 'POST', { projectId: destination ? Number(destination) : null, amount: amountValue });
          setAmount('');
        })}>
          <Field label="Destino"><select value={destination} onChange={e => setDestination(e.target.value)}><option value="">Fundo ambiental</option>
            {projects.filter(p => p.active).map(p => <option key={p.id} value={p.id}>{p.name}</option>)}</select></Field>
          <Field label="Valor (R$)"><input value={amount} onChange={e => setAmount(e.target.value)} placeholder="0,00" inputMode="decimal" required/></Field>
          <button className="primary" disabled={action.busy}><Coins size={17}/>Registrar destinação</button>
        </form>
      </Card>
    </div>
    <Card><h2>Destinações e estornos</h2>
      {!allocations.length ? <Empty>Nenhum lançamento neste recorte.</Empty> :
        <div className="table-wrap"><table><thead><tr><th>Data</th><th>Destino</th><th>Valor</th><th>Movimento</th><th>Ação</th></tr></thead>
          <tbody>{allocations.map(a => <tr key={a.id}><td>{formatDate(a.at)}</td><td>{destinationName(a.projectId)}</td>
            <td>{currency.format(a.amount)}</td><td>{a.reversalOf ? 'Estorno #' + a.reversalOf : 'Destinação #' + a.id}</td>
            <td>{!a.reversalOf && !allocations.some(other => other.reversalOf === a.id) && <button className="link-button" onClick={() => { setReversal(a.id); setReason(''); }}>Estornar</button>}</td>
          </tr>)}</tbody>
        </table></div>}
      {reversal && <form className="form-row" onSubmit={event => submit(event, async () => {
        await request('/allocations/' + reversal + '/reverse', 'POST', { reason }); setReversal(undefined);
      })}>
        <Field label={'Justificativa do estorno #' + reversal}><input maxLength={160} value={reason} required onChange={e => setReason(e.target.value)}/></Field>
        <button className="secondary" disabled={action.busy}>Confirmar estorno</button>
        <button type="button" className="link-button" onClick={() => setReversal(undefined)}>Voltar</button>
      </form>}
    </Card>
    <Card><details><summary>Trilha de auditoria</summary>
      {data.data?.audit.length ? <div className="table-wrap"><table><thead><tr><th>Data</th><th>Operação</th><th>Detalhe</th></tr></thead>
        <tbody>{data.data.audit.slice(0, 100).map((item, i) => <tr key={i}><td>{new Date(item.time).toLocaleString('pt-BR')}</td><td>{item.operation}</td><td>{item.detail}</td></tr>)}</tbody></table></div>
        : <Empty>Nenhuma operação registrada.</Empty>}
    </details></Card>
  </>;
}

function FactorView() {
  const data = useData<Factor[]>('/factors');
  const action = useAction();
  const [fuel, setFuel] = useState('');
  const [factor, setFactor] = useState('');
  const [price, setPrice] = useState('');
  const [from, setFrom] = useState(new Date().toLocaleDateString('en-CA', {timeZone:'America/Sao_Paulo'}));
  const [active, setActive] = useState(true);
  const [saved, setSaved] = useState(false);
  function create(event: FormEvent) {
    event.preventDefault();
    setSaved(false);
    void action.run(async () => {
      if (![factor, price].every(value => /^\d+(?:[.,]\d{1,6})?$/.test(value.trim()))) throw new Error('Informe fator e valor como números decimais.');
      await request('/factors', 'POST', { fuel, factor: asNumber(factor), price: asNumber(price), from, active });
      data.reload(); setSaved(true);
    });
  }
  return <>
    <Heading icon={<Settings2/>} title="Parâmetros de cálculo" detail="Fatores de emissão, valores de referência e versões por combustível." />
    <Notice error={action.error || data.error} />
    {saved && <Notice>Versão registrada.</Notice>}
    <Card><h2>Nova versão</h2>
      <form className="stack form-row" onSubmit={create}>
        <div className="filters">
          <Field label="Combustível"><input value={fuel} onChange={e => setFuel(e.target.value)} list="fuel-options" required maxLength={45} placeholder="Ex.: Gasolina"/>
            <datalist id="fuel-options">{[...new Set(data.data?.map(f => f.fuel))].map(item => <option key={item} value={item}/>)}</datalist></Field>
          <Field label="Fator (kg CO₂e/L)"><input value={factor} onChange={e => setFactor(e.target.value)} inputMode="decimal" required placeholder="2,577"/></Field>
          <Field label="Referência (R$/kg)"><input value={price} onChange={e => setPrice(e.target.value)} inputMode="decimal" required placeholder="0,50"/></Field>
          <Field label="Vigente a partir de"><input value={from} onChange={e => setFrom(e.target.value)} type="date" required/></Field>
        </div>
        <div className="actions"><label className="check"><input type="checkbox" checked={active} onChange={e => setActive(e.target.checked)}/>Disponível para cálculo</label>
          <button className="primary" disabled={action.busy}><Plus size={17}/>Salvar versão</button></div>
      </form>
    </Card>
    <Card><h2>Histórico de versões</h2>
      <div className="table-wrap"><table><thead><tr><th>Combustível</th><th>Fator</th><th>Referência</th><th>Vigência</th><th>Situação</th><th>Ação</th></tr></thead>
        <tbody>{data.data?.map(item => <tr key={item.id}><td>{item.fuel}</td><td>{item.factor.toLocaleString('pt-BR', { maximumFractionDigits: 6 })}</td>
          <td>{item.price.toLocaleString('pt-BR', {minimumFractionDigits:2, maximumFractionDigits:6})}</td><td>{formatDate(item.from)}</td>
          <td><span className={'tag ' + (item.active ? 'tag-paga' : '')}>{item.active ? 'Ativa' : 'Inativa'}</span></td><td>
          <button className="link-button" onClick={() => { setFuel(item.fuel); setFactor(String(item.factor)); setPrice(String(item.price)); setActive(item.active); window.scrollTo(0, 0); }}>Usar como base</button>
        </td></tr>)}</tbody></table></div>
    </Card>
  </>;
}

function AdminView({ activeId }: { activeId: number }) {
  const people = useData<Account[]>('/people');
  const action = useAction();
  const nameInput = useRef<HTMLInputElement>(null);
  const cancelDeletionButton = useRef<HTMLButtonElement>(null);
  const [editedAccount, setEditedAccount] = useState<Account | null>(null);
  const [deleting, setDeleting] = useState<Account | null>(null);
  const [message, setMessage] = useState('');
  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [role, setRole] = useState<Role>('GESTOR');
  const editing = editedAccount !== null;
  const needsPassword = !editedAccount?.email;
  const availableRoles: Role[] = editing ? Object.keys(roles) as Role[] : ['GESTOR', 'ENGENHARIA', 'ADMINISTRADOR'];

  useEffect(() => {
    if (deleting) cancelDeletionButton.current?.focus();
  }, [deleting]);

  function loadForm(person?: Account) {
    action.setError('');
    setMessage('');
    setDeleting(null);
    setEditedAccount(person ?? null);
    setName(person?.name ?? '');
    setEmail(person?.email ?? '');
    setPassword('');
    setRole(person?.role ?? 'GESTOR');
    nameInput.current?.focus();
  }

  function save(event: FormEvent) {
    event.preventDefault();
    setMessage('');
    void action.run(async () => {
      const account = { name, role, email, password };
      if (editedAccount) await request('/people/' + editedAccount.id, 'PATCH', account);
      else await request('/people', 'POST', account);
      loadForm();
      setMessage(editing ? 'Alterações salvas.' : 'Conta cadastrada.');
      people.reload();
    });
  }

  function confirmDeletion(person: Account) {
    void action.run(async () => {
      await request('/people/' + person.id, 'DELETE');
      if (editedAccount?.id === person.id) loadForm();
      setDeleting(null);
      setMessage('Conta excluída.');
      people.reload();
    });
  }

  return <>
    <Heading icon={<Users/>} title="Usuários e perfis" detail="Contas fictícias e permissões da demonstração." />
    <Card><h2>{editing ? 'Editar usuário' : 'Cadastrar perfil interno'}</h2>
      {deleting === null && <Notice error={action.error}>{message}</Notice>}
      <form className="form-row" onSubmit={save}>
        <Field label="Apelido fictício"><input ref={nameInput} maxLength={55} required value={name} onChange={e => setName(e.target.value)} placeholder="Ex.: Gestor de teste"/></Field>
        <Field label="E-mail fictício"><input type="email" autoComplete="off" maxLength={72} required value={email} onChange={e => setEmail(e.target.value)} placeholder="conta@ppa.test"/></Field>
        <Field label={needsPassword ? 'Senha inicial' : 'Nova senha (opcional)'}><input type="password" autoComplete="new-password" minLength={8} maxLength={72} required={needsPassword} value={password} onChange={e => setPassword(e.target.value)}/></Field>
        <Field label="Perfil"><select value={role} onChange={e => setRole(e.target.value as Role)}>{availableRoles.map(r => <option key={r} value={r}>{roles[r]}</option>)}</select></Field>
        <button className="primary" disabled={action.busy || deleting !== null}>{editing ? <Save size={17}/> : <Plus size={17}/>}
          {editing ? 'Salvar alterações' : 'Cadastrar'}
        </button>
        {editing && <button type="button" className="secondary" disabled={action.busy} onClick={() => loadForm()}>Cancelar edição</button>}
      </form>
    </Card>
    <Card><h2>Perfis cadastrados</h2>
      <Notice error={people.error}/>
      <div className="table-wrap"><table><thead><tr><th>Conta</th><th>Nome</th><th>E-mail</th><th>Perfil</th><th>Ações</th></tr></thead>
        <tbody>{people.data?.map(p => <tr key={p.id}>
          <td>#{p.id}</td><td>{p.name}</td><td>{p.email ?? 'Sem credenciais'}</td><td>{roles[p.role]}</td>
          <td>{p.id <= 5 ? <span className="subtle">Conta de demonstração</span> :
            p.id === activeId ? <span className="subtle">Sua conta</span> :
              <div className="row-actions">
                <button type="button" className="secondary" disabled={action.busy} onClick={() => loadForm(p)}><Pencil size={15}/>Editar</button>
                <button type="button" className="secondary danger" disabled={action.busy} onClick={() => {
                  action.setError(''); setMessage(''); setDeleting(p);
                }}><Trash2 size={15}/>Excluir</button>
              </div>
          }</td>
        </tr>)}</tbody>
      </table></div>
      {deleting && <div className="account-confirm" role="group" aria-labelledby="delete-account-title">
        <h3 id="delete-account-title">Excluir {deleting.name}?</h3>
        <p>Esta conta perderá o acesso à plataforma.</p>
        <Notice error={action.error}/>
        <div className="row-actions">
          <button type="button" className="secondary danger" disabled={action.busy} onClick={() => confirmDeletion(deleting)}>
            <Trash2 size={15}/>Confirmar exclusão
          </button>
          <button ref={cancelDeletionButton} type="button" className="secondary" disabled={action.busy} onClick={() => {
            action.setError(''); setDeleting(null);
          }}>Cancelar exclusão</button>
        </div>
      </div>}
    </Card>
  </>;
}

function Stat({ icon, label, value }: { icon: ReactNode; label: string; value: string }) {
  return <div className="stat"><div className="stat-label">{icon}<span>{label}</span></div><strong>{value}</strong></div>;
}

function Transparency() {
  const [year, setYear] = useState('');
  const data = useData<PublicData>('/public' + (year ? '?year=' + year : ''));
  return <>
    <Heading icon={<Globe2/>} title="Transparência pública" detail="Arrecadação e aplicação de recursos em Santa Cruz do Sul."/>
    <Notice error={data.error}/>
    <Card>
      <div className="section-head"><h2>Totais agregados</h2><Field label="Ano"><select value={year} onChange={e => setYear(e.target.value)}>
        <option value="">Todos</option>{[nowYear, nowYear - 1].map(y => <option key={y}>{y}</option>)}
      </select></Field></div>
      {data.data?.generalOnly && <Notice>Exibimos os totais gerais para proteger a privacidade dos participantes.</Notice>}
      <div className="stats-grid">
        <Stat icon={<Wallet/>} label="Total arrecadado" value={currency.format(data.data?.collected ?? 0)}/>
        <Stat icon={<Trees/>} label="Total destinado" value={currency.format(data.data?.applied ?? 0)}/>
        <Stat icon={<Coins/>} label="Fundo ambiental" value={currency.format(data.data?.fund ?? 0)}/>
      </div>
    </Card>
    <div className="two-grid public-grid">
      <Card><h2>Aplicação por projeto</h2>
        {data.data?.projects.length ? <ul className="data-list">{data.data.projects.map(p => <li key={p.project}><span>{p.project}</span><strong>{currency.format(p.amount)}</strong></li>)}</ul> :
          <Empty>Nenhum projeto no recorte disponível.</Empty>}
      </Card>
      <Card><h2>Cinturão Verde</h2><a className="map-link" href="/cinturao-verde.png" target="_blank" rel="noreferrer">
        <img src="/cinturao-verde.png" width="600" height="666" alt="Mapa do Cinturão Verde de Santa Cruz do Sul e localização no Rio Grande do Sul"/></a>
        <p className="subtle">Mapa da apresentação do Programa Sistêmico Municipal de Preservação Ambiental.</p>
      </Card>
    </div>
  </>;
}

const articles = [
  { name: 'Reduzir emissões no dia a dia', category: 'Redução', icon: Fuel,
    content: 'Combinar deslocamentos, usar transporte coletivo quando possível e manter a manutenção do veículo em dia são formas de reduzir o consumo de combustível.' },
  { name: 'O que é compensação voluntária?', category: 'Compensação', icon: Leaf,
    content: 'A proposta financia iniciativas ambientais locais com contribuições voluntárias. A estimativa de CO₂ equivalente depende do combustível e do volume informado.' },
  { name: 'Cinturão Verde e nascentes', category: 'Ativos ambientais', icon: Droplets,
    content: 'A vegetação urbana e as áreas de nascente ajudam a proteger a biodiversidade e os recursos hídricos. Santa Cruz do Sul é o recorte municipal deste estudo.' },
];

function Education() {
  const [search, setSearch] = useState('');
  const [category, setCategory] = useState('');
  const [selected, setSelected] = useState<typeof articles[number]>();
  const normalized = (value: string) => value.toLocaleLowerCase('pt-BR').normalize('NFD').replace(/\p{Diacritic}/gu, '');
  const filtered = articles.filter(a => (!category || category === a.category) && normalized(a.name + ' ' + a.content).includes(normalized(search.trim())));
  return <>
    <Heading icon={<BookOpen/>} title="Educação ambiental" detail="Redução, compensação e preservação ambiental." />
    <Card><div className="filters">
      <Field label="Buscar"><input type="search" placeholder="Buscar por tema" value={search} onChange={e => { setSearch(e.target.value); setSelected(undefined); }}/></Field>
      <Field label="Categoria"><select value={category} onChange={e => { setCategory(e.target.value); setSelected(undefined); }}>
        <option value="">Todas</option>{articles.map(a => <option key={a.category}>{a.category}</option>)}
      </select></Field>
    </div>
    {selected ? <article className="article"><button className="link-button" onClick={() => setSelected(undefined)}>Voltar aos conteúdos</button><h2>{selected.name}</h2><p>{selected.content}</p></article> :
      filtered.length ? <ul className="data-list">{filtered.map(a => <li key={a.name}><a.icon size={19}/><button className="link-button" onClick={() => setSelected(a)}>{a.name}</button><span className="tag">{a.category}</span></li>)}</ul> :
      <Empty>Nenhum conteúdo encontrado. Explore as categorias disponíveis.</Empty>}
    </Card>
  </>;
}

function LoginView({ onLogin }: { onLogin: (session: Session) => void }) {
  const action = useAction();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  return <>
    <Heading icon={<ShieldCheck/>} title="Entrar na plataforma"/>
    <div className="login-layout">
      <Card className="login-card">
        <h2>Área restrita</h2>
        <form className="stack" onSubmit={event => {
          event.preventDefault();
          void action.run(async () => {
            const session = await request<Session>('/session/login', 'POST', { email, password });
            onLogin(session);
          });
        }}>
          <Notice error={action.error}/>
          <Field label="E-mail">
            <input type="email" autoComplete="username" required maxLength={100} value={email}
              onChange={e => setEmail(e.target.value)} placeholder="conta@ppa.test"/>
          </Field>
          <div className="field">
            <label htmlFor="login-password">Senha</label>
            <div className="password-box">
              <input id="login-password" type={showPassword ? 'text' : 'password'} autoComplete="current-password"
                maxLength={72} required value={password} onChange={e => setPassword(e.target.value)}/>
              <button type="button" className="icon-button" title={showPassword ? 'Ocultar senha' : 'Mostrar senha'}
                aria-label={showPassword ? 'Ocultar senha' : 'Mostrar senha'} onClick={() => setShowPassword(!showPassword)}>
                {showPassword ? <EyeOff size={17}/> : <Eye size={17}/>}
              </button>
            </div>
          </div>
          <button className="primary" disabled={action.busy}><LogIn size={17}/>{action.busy ? 'Entrando…' : 'Entrar'}</button>
        </form>
      </Card>
      <Card className="demo-accounts">
        <h2>Contas de demonstração</h2>
        <ul className="data-list">{(Object.keys(roles) as Role[]).map(role => <li key={role}>
          <span>{roles[role]}</span>
          <button className="link-button" type="button" onClick={() => {
            setEmail(demoEmails[role]); setPassword(''); action.setError('');
          }} aria-label={'Usar e-mail de ' + roles[role]}>{demoEmails[role]}</button>
        </li>)}</ul>
        <p className="demo-password">Senha das contas de demonstração <code>PpaDemo2026!</code></p>
      </Card>
    </div>
  </>;
}

function App() {
  const [session, setSession] = useState<Session | null>();
  const [error, setError] = useState('');
  const [view, setView] = useState<View>('login');
  const [menu, setMenu] = useState(false);
  const [opening, setOpening] = useState<HistoryRow | null>(null);
  const action = useAction();
  useEffect(() => {
    let live = true;
    const ended = () => { setSession(null); setOpening(null); setView('login'); };
    window.addEventListener('ppa-session-ended', ended);
    request<Session | null>('/session').then(updated => {
      if (live) { setSession(updated); if (updated) setView(defaultView[updated.person.role]); }
    }).catch(e => { if (live) { setError(e.message); setSession(null); } });
    return () => { live = false; window.removeEventListener('ppa-session-ended', ended); };
  }, []);
  function go(to: View) { setOpening(null); setView(to); setMenu(false); window.scrollTo(0, 0); }
  function signedIn(updated: Session) {
    setError('');
    setSession(updated);
    go(defaultView[updated.person.role]);
  }
  function logout() {
    void action.run(async () => {
      await request('/session/logout', 'POST');
      setSession(null);
      go('login');
    });
  }
  const role = session?.person.role;
  const nav = (to: View, label: string, icon: ReactNode) =>
    <button aria-current={view === to ? 'page' : undefined} className={'nav-button ' + (view === to ? 'selected' : '')} onClick={() => go(to)}>{icon}{label}</button>;
  return <div className="app">
    <header className="top">
      <button className="icon-button menu-toggle" aria-label={menu ? 'Fechar menu' : 'Abrir menu'} aria-expanded={menu} onClick={() => setMenu(!menu)}>{menu ? <X/> : <Menu/>}</button>
      <div className="brand"><div className="brand-mark"><Leaf size={23}/></div><div><strong>Preservação Ambiental</strong><span>Santa Cruz do Sul · RS</span></div></div>
      <div className="top-right"><span className="demo-badge">Demonstração</span>
        {session && <div className="signed-in">
          <span className="role-name">{roles[session.person.role]}</span>
          <button className="icon-button logout" title="Sair da conta" aria-label="Sair da conta" disabled={action.busy} onClick={logout}><LogOut size={17}/></button>
        </div>}</div>
    </header>
    <div className="layout">
      <aside className={'sidebar ' + (menu ? 'opened' : '')}>
        <nav aria-label="Navegação principal">
          <div className="nav-label">Área da plataforma</div>
          {!role && nav('login','Entrar',<LogIn size={19}/>)}
          {(role === 'CIDADAO' || role === 'EMPRESA') && <>
            {nav('calcular','Calcular emissões',<Calculator size={19}/>)}
            {nav('historico','Meu histórico',<ClipboardList size={19}/>)}
          </>}
          {role === 'GESTOR' && nav('gestao','Gestão de recursos',<Wallet size={19}/>)}
          {role === 'ENGENHARIA' && nav('parametros','Parâmetros de cálculo',<Settings2 size={19}/>)}
          {role === 'ADMINISTRADOR' && nav('usuarios','Usuários e perfis',<Users size={19}/>)}
          <div className="nav-label public-nav">Acesso público</div>
          {nav('transparencia','Transparência',<Globe2 size={19}/>)}
          {nav('educacao','Educação ambiental',<BookOpen size={19}/>)}
        </nav>
        <a className="repo-link" href="https://github.com/biga1500/AnaliseProjetoSistemas" target="_blank" rel="noreferrer"><FileText size={17}/>Documentação do projeto</a>
      </aside>
      <main>
        <Notice error={error || action.error}/>
        {session === undefined && view === 'login' ? <Empty>Carregando demonstração…</Empty> :
        <div className="workspace" key={(session?.person.id ?? 'public') + ':' + view}>
          {view === 'login' && <LoginView onLogin={signedIn}/>}
          {session && view === 'calcular' && <CalculatorView fuels={session.fuels} opening={opening} history={() => go('historico')}/>}
          {session && view === 'historico' && <HistoryView open={row => { setOpening(row); setView('calcular'); window.scrollTo(0,0); }}/>}
          {session && view === 'gestao' && <ManagerView session={session}/>}
          {session && view === 'parametros' && <FactorView/>}
          {session && view === 'usuarios' && <AdminView activeId={session.person.id}/>}
          {view === 'transparencia' && <Transparency/>}
          {view === 'educacao' && <Education/>}
        </div>}
        <footer><span>Programa Sistêmico Municipal de Preservação Ambiental</span><span>Projeto Integrador · UNISC</span></footer>
      </main>
    </div>
  </div>;
}

createRoot(document.getElementById('root')!).render(<App />);
