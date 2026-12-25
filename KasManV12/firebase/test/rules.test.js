const { test: run, before, after } = require('node:test');
const fs = require('fs');
const { initializeTestEnvironment, assertSucceeds: ok, assertFails: no } = require('@firebase/rules-unit-testing');
const { doc: rawDoc, setDoc, getDoc, writeBatch, increment, updateDoc, deleteDoc, collection: rawCollection, query, where, getDocs, setLogLevel, serverTimestamp, Timestamp } = require('firebase/firestore');
setLogLevel('silent');
const GB = 1073741824;
let env;
// كل اختبار يعمل مرتين: على النظام الأول في الجذر، وعلى شبكة مدير مستقلة
let tenant = '';
const own = p => (tenant && /^(accounts|ops|packages|cards|audit)(\/|$)/.test(p) ? `tenants/${tenant}/` : '') + p;
const doc = (d, p) => rawDoc(d, own(p)), collection = (d, p) => rawCollection(d, own(p));
const link = o => (tenant ? { ...o, tenant } : o);
const NET = 'network.rules';
// والثالثة على قاعدة المدير الخاصة، بنفس شروط الجذر
const test = (name, f) => {
  if (!/^(activation|any network|recovery)/.test(name)) run(name + ' [own database]', async () => { tenant = ''; await use('net/' + NET); try { await fill(); await f(); } finally { await use('firestore.rules'); } });
  for (const t of ['', 'mgr']) run(name + (t ? ' [tenant]' : ''), async () => { tenant = t; await fill(); await f(); }); };
const use = async file => { if (env) await env.cleanup(); env = await initializeTestEnvironment({ projectId: 'demo-kasman', firestore: { rules: fs.readFileSync(file, 'utf8') } }); };
before(() => use('firestore.rules'));
after(() => env.cleanup());
const db = u => env.authenticatedContext(u).firestore();
const seed = f => env.withSecurityRulesDisabled(c => f(c.firestore()));
const get = async p => { let d; await seed(async s => { d = (await getDoc(doc(s, p))).data(); }); return d; };
const fill = async () => {
  await env.clearFirestore();
  await seed(async s => {
    await setDoc(doc(s, 'config/main'), { owner: 'mgr' });
    const acc = (id, o) => Promise.all([
      setDoc(doc(s, 'logins/' + id), link({ account: id })),
      setDoc(doc(s, 'accounts/' + id), { active: true, balance: 0, creditLimit: 0, lastOp: '', network: 'n1', ...o })]);
    await acc('mgr', { role: 'manager' });
    await acc('dist', { role: 'distributor', creditLimit: 50000 });
    await acc('cli', { role: 'client', creditLimit: 1500, card: 'c1', svc: 'hotspot' });
    await acc('cli2', { role: 'client', creditLimit: 9000, card: 'c2', svc: 'hotspot' });
    await acc('rtr', { role: 'router' });
    await setDoc(doc(s, 'packages/p2'), { name: '2', bytes: 2 * GB, price: 500, prevPrice: 400, days: 0, umProfile: '2G', active: true });
    await setDoc(doc(s, 'packages/p4'), { name: '4', bytes: 4 * GB, price: 1000, prevPrice: 1000, days: 0, umProfile: '4G', active: true });
  });
};
const op = (who, role, o = {}) => {
  const c = o.count ?? 1, price = o.price ?? 500;
  return { account: who, by: who, byRole: role, kind: 'refill', svc: 'hotspot', network: 'n1', card: 'c1', packageId: 'p2',
    packageName: '2', bytes: 2 * GB, days: 0, umProfile: '2G', price, count: c, amount: price * c, delta: -price * c, cash: false, status: 'pending', ...o };
};
const send = (u, id, o, delta = o.delta) => {
  const d = db(u), b = writeBatch(d);
  b.set(doc(d, 'ops/' + id), o);
  b.update(doc(d, 'accounts/' + u), { balance: increment(delta), lastOp: id });
  return b.commit();
};
test('client refills own card and is charged, up to the credit limit', async () => {
  for (const i of [1, 2, 3]) await ok(send('cli', 'o' + i, op('cli', 'client')));
  await no(send('cli', 'o4', op('cli', 'client')));
  if ((await get('accounts/cli')).balance !== -1500) throw Error('balance');
});
test('client cannot cheat', async () => {
  const bad = [{ card: 'c2' }, { bytes: 48 * GB }, { price: 1, amount: 1, delta: -1 }, { price: 400 }, { kind: 'create' }, { status: 'done' },
    { count: 2 }, { days: 365 }, { delta: 0 }, { delta: 500 }, { network: 'n2' }, { cash: true }, { umProfile: '48G' }, { account: 'cli2' }];
  for (const b of bad) await no(send('cli', 'x', op('cli', 'client', b)));
  await no(send('cli', 'x', op('cli', 'client'), 0));
  await no(setDoc(doc(db('cli'), 'ops/x'), op('cli', 'client')));
  await no(updateDoc(doc(db('cli'), 'accounts/cli'), { balance: 99999 }));
  await no(updateDoc(doc(db('cli'), 'accounts/cli'), { creditLimit: 99999 }));
  await no(updateDoc(doc(db('cli'), 'accounts/cli'), { role: 'manager' }));
  await no(updateDoc(doc(db('cli'), 'packages/p2'), { price: 1 }));
});
test('client cannot change, delete or replay an op, or see others', async () => {
  await ok(send('cli', 'o1', op('cli', 'client')));
  const d = db('cli');
  await no(updateDoc(doc(d, 'ops/o1'), { status: 'failed' }));
  await no(deleteDoc(doc(d, 'ops/o1')));
  await no(send('cli', 'o1', op('cli', 'client')));
  await no(getDoc(doc(d, 'accounts/cli2')));
  await no(getDoc(doc(db('cli2'), 'ops/o1')));
  await no(getDocs(collection(d, 'ops')));
  await ok(getDocs(query(collection(d, 'ops'), where('account', '==', 'cli'))));
});
test('distributor: reserve, settle partially, refund the rest', async () => {
  await ok(send('dist', 'o1', op('dist', 'distributor', { kind: 'create', count: 10, card: '' })));
  const d = db('dist'), b = writeBatch(d);
  b.update(doc(d, 'ops/o1'), { status: 'done', count: 7, amount: 3500, delta: -3500 });
  b.update(doc(d, 'accounts/dist'), { balance: increment(1500), lastOp: 'o1' });
  await ok(b.commit());
  if ((await get('accounts/dist')).balance !== -3500) throw Error('balance');
  await no(updateDoc(doc(d, 'ops/o1'), { status: 'failed', count: 0, amount: 0, delta: 0 }));
});
test('distributor: full success, old offline price; no free refund, no payments', async () => {
  const d = db('dist');
  await ok(send('dist', 'o1', op('dist', 'distributor', { price: 400 })));
  await no(updateDoc(doc(d, 'ops/o1'), { status: 'done', count: 1, amount: 0, delta: 0 }));
  await ok(updateDoc(doc(d, 'ops/o1'), { status: 'done' }));
  await no(send('dist', 'o2', op('dist', 'distributor', { price: 100 })));
  await no(send('dist', 'o3', op('dist', 'distributor', { kind: 'payment', delta: 5000 })));
  await no(deleteDoc(doc(d, 'ops/o1')));
});
test('disabled account is blocked', async () => {
  await ok(updateDoc(doc(db('mgr'), 'accounts/dist'), { active: false }));
  await no(send('dist', 'o1', op('dist', 'distributor')));
});
test('router sees and finishes only pending client refills on its network', async () => {
  await send('cli', 'o1', op('cli', 'client'));
  await send('dist', 'o2', op('dist', 'distributor'));
  const d = db('rtr');
  const q = await ok(getDocs(query(collection(d, 'ops'), where('byRole', '==', 'client'), where('network', '==', 'n1'), where('status', '==', 'pending'))));
  if (q.size !== 1) throw Error('size');
  await no(updateDoc(doc(d, 'ops/o1'), { status: 'done', delta: 0 }));
  await no(updateDoc(doc(d, 'ops/o2'), { status: 'done' }));
  await ok(updateDoc(doc(d, 'ops/o1'), { status: 'done' }));
  await no(getDoc(doc(d, 'accounts/cli')));
});
test('manager can add, edit, delete, take payments', async () => {
  await send('cli', 'o1', op('cli', 'client'));
  const d = db('mgr'); let b = writeBatch(d);
  b.set(doc(d, 'ops/pay'), { account: 'cli', kind: 'payment', amount: 500, delta: 500, status: 'done' });
  b.update(doc(d, 'accounts/cli'), { balance: increment(500), lastOp: 'pay' });
  await ok(b.commit());
  b = writeBatch(d);
  b.delete(doc(d, 'ops/o1')); b.update(doc(d, 'accounts/cli'), { balance: increment(500) }); b.set(doc(d, 'audit/a'), { action: 'delete' });
  await ok(b.commit());
  if ((await get('accounts/cli')).balance !== 500) throw Error('balance');
});
// تأسيس شبكة: ما يكتبه التطبيق عند «إنشاء حساب مدير لشبكتي»
const found = (u, name, o = {}) => {
  const d = db(u), b = writeBatch(d);
  b.set(rawDoc(d, 'logins/' + u), { account: u, tenant: u, ...o.login });
  b.set(rawDoc(d, 'names/' + name), { mail: name + '@x', tenant: u, ...o.name });
  if (!o.bare) b.set(rawDoc(d, `tenants/${u}/accounts/${u}`), { role: 'manager', active: true, balance: 0, ...o.acc });
  return b.commit();
};
test('any network owner founds a separate network; networks never see each other', async () => {
  await no(getDoc(doc(db('omar'), 'packages/p2')));
  await no(setDoc(rawDoc(db('omar'), 'logins/omar'), { account: 'mgr' }));
  await no(setDoc(rawDoc(db('omar'), 'config/main'), { owner: 'omar' }));
  for (const o of [{ login: { tenant: 'mgr' } }, { login: { tenant: '' } }, { login: { account: 'mgr' } }, { name: { tenant: 'mgr' } }, { acc: { balance: 9 } }, { acc: { role: 'client' } }, { bare: true }]) await no(found('omar', 'omar', o));
  await ok(found('omar', 'omar'));
  await no(found('cli', 'cli9'));
  await no(found('ali', 'omar'));
  await ok(found('ali', 'ali'));
  const o = db('omar'), T = 'tenants/omar/', x = p => rawDoc(o, T + p);
  await ok(setDoc(x('packages/p1'), { name: '1' }));
  await ok(setDoc(x('accounts/c5'), { role: 'client', active: true, balance: 0 }));
  await ok(setDoc(rawDoc(o, 'logins/c5'), { account: 'c5', tenant: 'omar' }));
  await ok(setDoc(rawDoc(o, 'names/c5'), { mail: 'm', tenant: 'omar' }));
  await ok(getDocs(query(rawCollection(o, 'logins'), where('account', '==', 'c5'), where('tenant', '==', 'omar'))));
  await no(getDocs(rawCollection(o, 'logins')));
  // لا أحد يصل إلى شبكة غيره، ولا مالك التطبيق (mgr)
  await seed(async s => { for (const c of ['ops', 'cards', 'audit']) await setDoc(rawDoc(s, T + c + '/z'), { account: 'c5' }); await setDoc(rawDoc(s, own('ops/z')), { account: 'cli' }); });
  for (const u of ['mgr', 'ali', 'dist', 'cli', 'rtr']) for (const c of ['accounts', 'ops', 'cards', 'audit', 'packages']) {
    await no(getDocs(rawCollection(db(u), T + c)));
    await no(setDoc(rawDoc(db(u), T + c + '/hack'), { role: 'manager' }));
  }
  for (const c of ['accounts', 'ops', 'cards', 'audit', 'packages']) { await no(getDocs(collection(o, c))); await no(setDoc(doc(o, c + '/hack'), { a: 1 })); }
  await no(updateDoc(rawDoc(o, 'logins/cli'), { account: 'omar' }));
  await no(updateDoc(rawDoc(o, 'logins/cli'), { tenant: 'omar' }));
  await no(deleteDoc(rawDoc(o, 'logins/cli')));
  await no(setDoc(rawDoc(o, 'logins/new'), { account: 'cli', ...(tenant ? { tenant } : {}) }));
  await seed(async s => setDoc(rawDoc(s, 'names/taken'), link({ mail: 'a' })));
  await no(setDoc(rawDoc(o, 'names/taken'), { mail: 'evil', tenant: 'omar' }));
  await no(deleteDoc(rawDoc(o, 'names/taken')));
  await no(setDoc(rawDoc(db('mgr'), 'names/c5'), link({ mail: 'evil' })));
  await no(updateDoc(rawDoc(db('mgr'), 'logins/c5'), { account: 'x' }));
  await no(getDocs(rawCollection(o, 'customers')));
  await no(setDoc(rawDoc(o, 'licenses/ABCDEFGHJKLMN23'), { code: 'x' }));
});

test('client asks about own card, only its router answers', async () => {
  const ask = o => ({ network: 'n1', card: 'c1', svc: 'hotspot', status: 'ask', askedAt: serverTimestamp(), ...o });
  const c = doc(db('cli'), 'cards/cli'), r = doc(db('rtr'), 'cards/cli');
  await ok(getDoc(c));
  for (const b of [{ card: 'c2' }, { network: 'n2' }, { status: 'ok' }, { svc: 'x' }, { data: 'fake' }, { askedAt: Timestamp.fromMillis(1) }]) await no(setDoc(c, ask(b)));
  await no(setDoc(doc(db('cli'), 'cards/cli2'), ask({ card: 'c2' })));
  await ok(setDoc(c, ask(), { merge: true }));
  await no(getDoc(doc(db('cli2'), 'cards/cli')));
  await no(getDoc(doc(db('dist'), 'cards/cli')));
  const q = n => query(collection(db('rtr'), 'cards'), where('network', '==', n), where('status', '==', 'ask'));
  if ((await getDocs(q('n1'))).size !== 1) throw Error('router query');
  await no(getDocs(q('n2')));
  const answer = { status: 'ok', data: 'x', at: serverTimestamp() };
  await no(updateDoc(c, answer));
  await no(updateDoc(r, { ...answer, card: 'c9' }));
  await no(updateDoc(r, { ...answer, data: 'x'.repeat(600) }));
  await ok(updateDoc(r, answer));
  await no(updateDoc(r, answer));
  await ok(setDoc(c, ask({ svc: 'um' }), { merge: true }));
  if ((await get('cards/cli')).data !== 'x') throw Error('old answer kept while asking');
  await no(updateDoc(c, { data: 'fake' }));
});
test('activation: only the owner writes licences and sees customers', async () => {
  const id = 'ABCDEFGHJKLMN23', anon = env.unauthenticatedContext().firestore(), l = d => doc(d, 'licenses/' + id), c = d => doc(d, 'customers/' + id);
  for (const u of ['dist', 'cli', 'rtr']) { await no(setDoc(l(db(u)), { code: 'x', revoked: false })); await no(setDoc(c(db(u)), { name: 'x' })); }
  await no(setDoc(l(anon), { code: 'x', revoked: false }));
  await ok(setDoc(l(db('mgr')), { code: 'x', revoked: true }));
  await ok(setDoc(c(db('mgr')), { name: 'x', phone: '7' }));
  await ok(getDoc(l(anon)));
  await no(getDocs(collection(anon, 'licenses')));
  await no(updateDoc(l(anon), { revoked: false }));
  await no(deleteDoc(l(db('dist'))));
  await no(getDoc(c(anon)));
  await no(getDoc(c(db('dist'))));
  await ok(getDocs(collection(db('mgr'), 'customers')));
  await ok(deleteDoc(l(db('mgr'))));
});
test('activation: a trial starts once, at server time', async () => {
  const anon = env.unauthenticatedContext().firestore(), t = id => doc(anon, 'trials/' + id), id = 'ABCDEFGHJKLMN23';
  await no(setDoc(t(id), { at: Timestamp.fromMillis(Date.now() + 9e8) }));
  await no(setDoc(t(id), { at: serverTimestamp(), x: 1 }));
  await no(setDoc(t('short'), { at: serverTimestamp() }));
  await ok(setDoc(t(id), { at: serverTimestamp() }));
  await no(setDoc(t(id), { at: serverTimestamp() }));
  await no(deleteDoc(t(id)));
  await ok(getDoc(t(id)));
  await no(getDocs(collection(anon, 'trials')));
});
test('usernames: anyone resolves one, only the manager writes; manager can purge an account', async () => {
  const anon = env.unauthenticatedContext().firestore(), n = d => doc(d, 'names/ali');
  await ok(setDoc(n(db('mgr')), link({ mail: 'ali+x@kasman.local' })));
  await ok(getDoc(n(anon)));
  await no(getDocs(collection(anon, 'names')));
  for (const u of ['dist', 'cli', 'rtr']) { await no(setDoc(n(db(u)), link({ mail: 'evil' }))); await no(deleteDoc(n(db(u)))); }
  await no(setDoc(n(anon), { mail: 'evil' }));
  await seed(async s => { await setDoc(doc(s, 'audit/a1'), { op: 'o1' }); });
  await no(deleteDoc(doc(db('dist'), 'audit/a1')));
  await ok(deleteDoc(doc(db('mgr'), 'audit/a1')));
  await ok(deleteDoc(doc(db('mgr'), 'accounts/cli')));
  await no(send('cli', 'z', op('cli', 'client')));
});
test('recovery mail: second login of the manager and app owner; other networks cannot impersonate the owner', async () => {
  const mail = db('mgrmail');
  await no(getDocs(collection(mail, 'accounts')));
  await no(setDoc(rawDoc(db('dist'), 'logins/mgrmail'), link({ account: 'mgr' })));
  await ok(setDoc(rawDoc(db('mgr'), 'logins/mgrmail'), link({ account: 'mgr' })));
  await ok(getDocs(collection(mail, 'accounts')));
  await ok(getDocs(rawCollection(mail, 'customers')));
  // مدير شبكة أخرى يصنع دخولاً باسم حساب المالك: لا يصبح مالكاً
  await ok(found('omar', 'omar'));
  await ok(setDoc(rawDoc(db('omar'), 'logins/fake'), { account: 'mgr', tenant: 'omar' }));
  await no(setDoc(rawDoc(db('omar'), 'logins/fake2'), { account: 'mgr', tenant: 'mgr' }));
  await no(setDoc(rawDoc(db('omar'), 'logins/fake2'), { account: 'mgr' }));
  for (const u of ['dist', 'cli', 'rtr']) await no(getDocs(rawCollection(db(u), 'customers')));
  await no(getDocs(rawCollection(db('fake'), 'customers')));
  await no(setDoc(rawDoc(db('fake'), 'licenses/ABCDEFGHJKLMN23'), { code: 'x' }));
  await no(getDocs(collection(db('fake'), 'accounts')));
  // إلغاء الدخول القديم بعد الاسترجاع
  await ok(deleteDoc(rawDoc(mail, 'logins/mgr')));
  await no(getDocs(collection(db('mgr'), 'accounts')));
});

test('any network: closing the central project stops new networks, existing ones keep working', async () => {
  await ok(found('omar', 'omar'));
  await seed(async s => updateDoc(rawDoc(s, 'config/main'), { closed: true }));
  await no(found('ali', 'ali'));
  await ok(getDocs(rawCollection(db('omar'), 'tenants/omar/accounts')));
  await ok(getDocs(collection(db('mgr'), 'accounts')));
  await no(updateDoc(rawDoc(db('omar'), 'config/main'), { closed: false }));
  await no(updateDoc(rawDoc(db('mgr'), 'config/main'), { closed: false }));
});

run('own database: first manager founds it once, strangers get nothing', async () => {
  tenant = ''; await use('net/' + NET); await env.clearFirestore();
  const found = (u, o = {}, skip = '') => { const d = db(u), b = writeBatch(d);
    if (skip !== 'config') b.set(rawDoc(d, 'config/main'), { manager: u, code: 'ABCDEFGH', ...o.config });
    if (skip !== 'login') b.set(rawDoc(d, 'logins/' + u), { account: u, tenant: '', ...o.login });
    b.set(rawDoc(d, 'names/' + u), { mail: u + '@kasman.local', tenant: '' });
    if (skip !== 'account') b.set(rawDoc(d, 'accounts/' + u), { role: 'manager', active: true, balance: 0, ...o.account });
    return b.commit(); };
  await no(found('a', { config: { manager: 'b' } })); await no(found('a', { config: { x: 1 } })); await no(found('a', { login: { account: 'b' } }));
  await no(found('a', { account: { role: 'client' } })); await no(found('a', { account: { balance: 5 } }));
  for (const s of ['config', 'login', 'account']) await no(found('a', {}, s));
  await ok(found('a')); await no(found('b')); await no(found('a'));
  await ok(getDocs(rawCollection(db('a'), 'accounts')));
  await no(getDocs(rawCollection(db('b'), 'accounts'))); await no(getDoc(rawDoc(db('b'), 'config/main'))); await no(getDocs(rawCollection(db('b'), 'names')));
  await no(setDoc(rawDoc(db('b'), 'logins/b'), { account: 'a' })); await no(setDoc(rawDoc(db('b'), 'accounts/b'), { role: 'manager', active: true, balance: 0 }));
  await no(updateDoc(rawDoc(db('a'), 'config/main'), { manager: 'b' }));
  await ok(getDoc(rawDoc(env.unauthenticatedContext().firestore(), 'names/nobody')));
  await use('firestore.rules');
});
run('network code: written once, read by code only', async () => {
  tenant = ''; await fill(); const d = env.unauthenticatedContext().firestore();
  const n = { project: 'kasman-net-ab12cd', key: 'AIza' + 'x'.repeat(35), app: '1:347475387636:android:fd406d740c72eb75e6eaa1', at: serverTimestamp() }, p = c => rawDoc(d, 'networks/' + c);
  for (const b of [{ project: 'evil.com/x' }, { key: 'short' }, { app: 'x' }, { at: 5 }, { more: 1 }]) await no(setDoc(p('ABCD2345'), { ...n, ...b }));
  await no(setDoc(p('abc'), n)); await no(setDoc(p('ABCD0000'), n));
  await ok(setDoc(p('ABCD2345'), n)); await no(setDoc(p('ABCD2345'), { ...n, project: 'other-project' })); await no(deleteDoc(p('ABCD2345')));
  await ok(getDoc(p('ABCD2345'))); await no(getDocs(rawCollection(d, 'networks')));
});
