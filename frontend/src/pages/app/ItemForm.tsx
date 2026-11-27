import { useEffect, useState, type FormEvent } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { api, errorMessage } from '../../api/client';
import type { Category, Item, ItemType, Visibility } from '../../api/types';
import { Alert, Checkbox, Field, Loading } from '../../components/ui';
import { useI18n } from '../../lib/i18n';

const DEFAULT_VIS: Visibility = { name: true, description: false, photo: false, category: true, reward: true, lostStatus: true };

export default function ItemForm() {
  const { id } = useParams();
  const editing = !!id;
  const { t, lang } = useI18n();
  const navigate = useNavigate();
  const [categories, setCategories] = useState<Category[]>([]);
  const [loaded, setLoaded] = useState(!editing);
  const [itemType, setItemType] = useState<ItemType>('FINDME');
  const [categoryCode, setCategoryCode] = useState('KEYS');
  const [name, setName] = useState('');
  const [description, setDescription] = useState('');
  const [serialNumber, setSerialNumber] = useState('');
  const [greetingText, setGreetingText] = useState('');
  const [finderReward, setFinderReward] = useState('');
  const [active, setActive] = useState(true);
  const [visibility, setVisibility] = useState<Visibility>(DEFAULT_VIS);
  const [qrLabel, setQrLabel] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    api<Category[]>('/api/categories').then(setCategories).catch(() => undefined);
    if (editing) {
      api<Item>(`/api/items/${id}`).then((i) => {
        setItemType(i.itemType);
        setCategoryCode(i.categoryCode);
        setName(i.name);
        setDescription(i.description ?? '');
        setSerialNumber(i.serialNumber ?? '');
        setGreetingText(i.greetingText ?? '');
        setFinderReward(i.finderReward ?? '');
        setActive(i.active);
        setVisibility(i.visibility);
        setLoaded(true);
      }).catch((e) => setError(errorMessage(e)));
    }
  }, [editing, id]);

  const submit = async (e: FormEvent) => {
    e.preventDefault();
    setBusy(true);
    setError('');
    const body = { itemType, categoryCode, name, description, serialNumber, greetingText, finderReward, active, visibility, qrLabel: qrLabel || null };
    try {
      const saved = await api<Item>(editing ? `/api/items/${id}` : '/api/items', { method: editing ? 'PATCH' : 'POST', body });
      navigate(`/app/items/${saved.id}`);
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  if (!loaded) return error ? <Alert kind="error">{error}</Alert> : <Loading />;
  const vis = (k: keyof Visibility) => (
    <Checkbox key={k} checked={visibility[k]} onChange={(v) => setVisibility({ ...visibility, [k]: v })}>{t('item.vis.' + k)}</Checkbox>
  );

  return (
    <div className="card narrow" style={{ margin: '0 auto' }}>
      <h1>{editing ? t('item.edit') : t('item.new')}</h1>
      <form onSubmit={submit}>
        <Alert kind="error">{error}</Alert>
        <fieldset className="field" style={{ border: 'none', padding: 0 }} disabled={editing}>
          <legend style={{ fontWeight: 600, marginBottom: 6 }}>{t('item.type')}</legend>
          {(['FINDME', 'CONTACTME'] as ItemType[]).map((ty) => (
            <label className="check" key={ty}>
              <input type="radio" name="type" checked={itemType === ty} onChange={() => setItemType(ty)} />
              <span><strong>{t('type.' + ty)}</strong> – <span className="muted">{t(`type.${ty}.desc`)}</span></span>
            </label>
          ))}
          {editing && <div className="hint">{t('item.typeFixed')}</div>}
        </fieldset>
        <Field label={t('item.category')}>
          {(fid) => (
            <select id={fid} value={categoryCode} onChange={(e) => setCategoryCode(e.target.value)}>
              {categories.map((c) => <option key={c.code} value={c.code}>{lang === 'en' ? c.nameEn : c.nameDe}</option>)}
            </select>
          )}
        </Field>
        <Field label={`${t('item.name')} *`}>{(fid) => <input id={fid} type="text" required maxLength={120} value={name} onChange={(e) => setName(e.target.value)} />}</Field>
        <Field label={`${t('item.description')} (${t('common.optional')})`}>{(fid) => <textarea id={fid} maxLength={2000} value={description} onChange={(e) => setDescription(e.target.value)} />}</Field>
        <Field label={`${t('item.serial')} (${t('common.optional')})`} hint="Wird nie öffentlich angezeigt.">{(fid) => <input id={fid} type="text" maxLength={120} value={serialNumber} onChange={(e) => setSerialNumber(e.target.value)} />}</Field>
        <Field label={`${t('item.greeting')} (${t('common.optional')})`} hint={t('item.greetingHint')}>{(fid) => <textarea id={fid} maxLength={1000} value={greetingText} onChange={(e) => setGreetingText(e.target.value)} />}</Field>
        {itemType === 'FINDME' && (
          <Field label={`${t('item.reward')} (${t('common.optional')})`}>{(fid) => <input id={fid} type="text" maxLength={200} value={finderReward} onChange={(e) => setFinderReward(e.target.value)} placeholder={t('item.rewardPlaceholder')} />}</Field>
        )}
        {!editing && (
          <Field label={`${t('item.qrLabel')} (${t('common.optional')})`}>{(fid) => <input id={fid} type="text" maxLength={60} value={qrLabel} onChange={(e) => setQrLabel(e.target.value)} />}</Field>
        )}
        <fieldset className="field" style={{ border: '1px solid var(--border)', borderRadius: 8, padding: 12 }}>
          <legend style={{ fontWeight: 600 }}>{t('item.visibility')}</legend>
          {vis('name')}{vis('category')}{vis('description')}{vis('photo')}
          {itemType === 'FINDME' && <>{vis('reward')}{vis('lostStatus')}</>}
        </fieldset>
        {editing && <Checkbox checked={active} onChange={setActive}>{t('item.active')}</Checkbox>}
        <div className="row">
          <button className="btn" type="submit" disabled={busy}>{t('common.save')}</button>
          <button className="btn ghost" type="button" onClick={() => navigate(-1)}>{t('common.cancel')}</button>
        </div>
      </form>
    </div>
  );
}
