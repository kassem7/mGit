// الطلبات نفسها التي يرسلها سكربت الراوتر (انظر RouterScript.java) على محاكي Auth وFirestore
const { test, before, after } = require('node:test');
const assert = require('node:assert');
const fs = require('fs');
const { initializeTestEnvironment } = require('@firebase/rules-unit-testing');
const { doc, setDoc, getDoc } = require('firebase/firestore');
const P = 'demo-kasman-router', docs = `http://127.0.0.1:8080/v1/projects/${P}/databases/(default)/documents`;
const src = fs.readFileSync('../app/src/main/java/com/kassem/skymanv2/accounting/RouterScript.java', 'utf8');
const eq = (f, v) => ({ fieldFilter: { field: { fieldPath: f }, op: 'EQUAL', value: { stringValue: v } } });
let env, tk;
const post = (url, b) => fetch(url, { method: 'POST', headers: { 'Content-Type': 'application/json', ...(tk && { Authorization: 'Bearer ' + tk }) }, body: JSON.stringify(b) });
const auth = (m, b) => fetch(`http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1/accounts:${m}?key=k`, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(b) }).then(r => r.json());
// نفس دالة val في السكربت
const val = (json, key, wrapped) => {
  let a = json.indexOf(`"${key}":`); if (a < 0) return '';
  a += key.length + 3;
  if (wrapped) a = json.indexOf('Value":', a) + 7;
  a = json.indexOf('"', a) + 1;
  return json.slice(a, json.indexOf('"', a));
};
before(async () => {
  env = await initializeTestEnvironment({ projectId: P, firestore: { rules: fs.readFileSync('firestore.rules', 'utf8') } });
  await env.clearFirestore();
});
after(() => env.cleanup());
for (const T of ['', 'tenants/omar/']) test('router script requests: login, fetch one order, claim it once, report failure ' + T, async () => {
  tk = ''; const at = p => T + p, find = docs + (T && '/tenants/omar') + ':runQuery';
  const cred = { email: (T ? 'router2' : 'router1') + '@kasman.local', password: 'secret123', returnSecureToken: true };
  const up = await auth('signUp', cred); assert.ok(up.localId, JSON.stringify(up));
  const text = JSON.stringify(await auth('signInWithPassword', cred), null, 2);
  const token = val(text, 'idToken'); assert.ok(token.length > 50);
  // محاكي المصادقة يعمل لمشروع demo-kasman؛ نبني رمزاً مماثلاً لمشروع هذا الاختبار
  const [h, p] = token.split('.');
  const c = JSON.parse(Buffer.from(p, 'base64url'));
  tk = h + '.' + Buffer.from(JSON.stringify({ ...c, aud: P, iss: `https://securetoken.google.com/${P}` })).toString('base64url') + '.';
  const op = { account: 'c', byRole: 'client', network: 'شبكة 1', status: 'pending', card: 'c1', svc: 'hotspot', umProfile: '2G', bytes: 2147483648, days: 0, delta: -500, note: '', executor: '' };
  await env.withSecurityRulesDisabled(async x => {
    const s = x.firestore();
    await setDoc(doc(s, 'logins/' + up.localId), { account: 'r', ...(T && { tenant: 'omar' }) });
    await setDoc(doc(s, at('accounts/r')), { role: 'router', active: true, network: 'شبكة 1' });
    await setDoc(doc(s, at('ops/o1')), op);
    await setDoc(doc(s, at('ops/other')), { ...op, network: 'n2' });
  });
  const q = { structuredQuery: { from: [{ collectionId: 'ops' }], where: { compositeFilter: { op: 'AND', filters: [eq('byRole', 'client'), eq('network', 'شبكة 1'), eq('status', 'pending')] } }, limit: 1 } };
  let r = await post(find, q); let t = await r.text();
  assert.equal(r.status, 200, t);
  assert.ok(t.includes('"fields"'));
  assert.equal(val(t, 'card', 1), 'c1'); assert.equal(val(t, 'svc', 1), 'hotspot');
  assert.equal(val(t, 'bytes', 1), '2147483648'); assert.equal(val(t, 'days', 1), '0'); assert.equal(val(t, 'umProfile', 1), '2G');
  const name = val(t, 'name'); assert.ok(name.endsWith('/documents/' + at('ops/o1')), name);
  // جسم الحجز مأخوذ من ملف جافا نفسه
  const body = [...src.split('static String commitBody()')[1].split('}\n\n')[0].matchAll(/"((?:\\.|[^"\\])*)"/g)].map(m => JSON.parse(`"${m[1]}"`)).join('');
  const commit = s => post(docs + ':commit', JSON.parse(body.replace('DOC', name).replace('STATE', s)));
  assert.equal((await commit('done')).status, 200);
  assert.equal((await commit('done')).status, 403, 'لا يُنفذ الطلب مرتين');
  assert.equal((await commit('error')).status, 200, 'الإبلاغ عن فشل بعد الحجز');
  await env.withSecurityRulesDisabled(async x => { const d = (await getDoc(doc(x.firestore(), at('ops/o1')))).data(); assert.equal(d.status, 'error'); assert.equal(d.delta, -500); });
  t = await (await post(find, q)).text();
  assert.ok(!t.includes('"fields"'));
});
