let authorization = '';
const status = document.querySelector('#status');
const response = document.querySelector('#response');
const identity = document.querySelector('#identity');
async function call(path, options = {}) {
  try {
    const result = await fetch(path, options);
    const body = await result.json();
    status.textContent = `${options.method || 'GET'} ${path} → HTTP ${result.status}`;
    response.textContent = JSON.stringify(body, null, 2);
    return {ok: result.ok, body};
  } catch {
    status.textContent = 'Сервиске қосылу мүмкін болмады';
    response.textContent = '';
    return {ok: false};
  }
}
document.querySelector('#login').onsubmit = async event => {
  event.preventDefault();
  const fields = new FormData(event.currentTarget);
  const bytes = new TextEncoder().encode(`${fields.get('username')}:${fields.get('password')}`);
  const candidate = 'Basic ' + btoa(String.fromCharCode(...bytes));
  authorization = '';
  identity.textContent = 'Кіру тексерілуде…';
  const result = await call('/api/me', {headers: {Authorization: candidate}});
  if (result.ok) authorization = candidate;
  identity.textContent = result.ok ? `${result.body.username} · ${result.body.role}` : 'Сіз жүйеге кірген жоқсыз';
};
document.querySelector('#logout').onclick = () => {
  authorization = '';
  document.querySelector('#login').reset();
  identity.textContent = 'Сіз жүйеге кірген жоқсыз';
  status.textContent = 'Сіз жүйеден шықтыңыз';
  response.textContent = '';
};
document.querySelector('#register').onsubmit = async event => {
  event.preventDefault();
  const form = event.currentTarget;
  const result = await call('/api/auth/register', {
    method: 'POST', headers: {'Content-Type': 'application/json'},
    body: JSON.stringify(Object.fromEntries(new FormData(form)))
  });
  if (result.ok) form.reset();
};
document.querySelectorAll('[data-path]').forEach(button => {
  button.onclick = () => call(button.dataset.path, {headers: authorization ? {Authorization: authorization} : {}});
});

document.querySelector('#note').onsubmit = async event => {
  event.preventDefault();
  const form = event.currentTarget;
  const headers = {'Content-Type': 'application/json'};
  if (authorization) headers.Authorization = authorization;
  const result = await call('/api/notes', {
    method: 'POST', headers,
    body: JSON.stringify(Object.fromEntries(new FormData(form)))
  });
  if (result.ok) form.reset();
};
