/* ============================================================
   app.js — 门禁、外壳、路由
   ============================================================ */
import { api, session, API_BASE, ROLE_LABEL } from './api.js';
import { h, clear, toast, roleLabel } from './ui.js';
import { studentMarket, studentSchedule } from './views-student.js';
import { courseList, courseEditor, courseStudents } from './views-teacher.js';
import {
  adminUsers, adminEnrollments, adminConfig, adminLogs, adminDiagnostic
} from './views-admin.js';

const LANDING = { STUDENT: '/market', TEACHER: '/courses', ADMIN: '/users' };

const NAV = {
  STUDENT: [
    { path: '/market', label: '课程市场' },
    { path: '/schedule', label: '我的课表' }
  ],
  TEACHER: [
    { path: '/courses', label: '我的课程' },
    { path: '/courses/new', label: '新建课程' }
  ],
  ADMIN: [
    { path: '/users', label: '用户管理' },
    { path: '/enrollments', label: '选课记录' },
    { path: '/courses', label: '课程管理' },
    { path: '/config', label: '时间窗' },
    { path: '/logs', label: '操作日志' },
    { path: '/diagnostic', label: '数据一致性' }
  ]
};

const ROUTES = [
  { path: '/market', roles: ['STUDENT'], view: studentMarket },
  { path: '/schedule', roles: ['STUDENT'], view: studentSchedule },
  { path: '/courses', roles: ['TEACHER', 'ADMIN'], view: courseList },
  { path: '/courses/new', roles: ['TEACHER', 'ADMIN'], view: courseEditor },
  { path: '/courses/:id/edit', roles: ['TEACHER', 'ADMIN'], view: courseEditor },
  { path: '/courses/:id/students', roles: ['TEACHER', 'ADMIN'], view: courseStudents },
  { path: '/users', roles: ['ADMIN'], view: adminUsers },
  { path: '/enrollments', roles: ['ADMIN'], view: adminEnrollments },
  { path: '/config', roles: ['ADMIN'], view: adminConfig },
  { path: '/logs', roles: ['ADMIN'], view: adminLogs },
  { path: '/diagnostic', roles: ['ADMIN'], view: adminDiagnostic }
].sort((a, b) => a.path.split('/').length - b.path.split('/').length);

const appRoot = document.getElementById('app');
let mainEl = null;
let shellBuilt = false;
let ROLE = '';

/* --------------------------- 路由 --------------------------- */

function currentPath() {
  const raw = location.hash.replace(/^#/, '');
  return raw && raw.startsWith('/') ? raw : '/';
}

function matchRoute(path) {
  const parts = path.split('/').filter(Boolean);
  for (const route of ROUTES) {
    const segs = route.path.split('/').filter(Boolean);
    if (segs.length !== parts.length) continue;
    const params = {};
    let ok = true;
    for (let i = 0; i < segs.length; i += 1) {
      if (segs[i].startsWith(':')) params[segs[i].slice(1)] = decodeURIComponent(parts[i]);
      else if (segs[i] !== parts[i]) { ok = false; break; }
    }
    if (ok) return { route, params };
  }
  return null;
}

/** 导航高亮：/courses 下的 new / :id/edit / :id/students 都算“课程”这一项 */
function isActiveNav(target, path) {
  if (path === target) return true;
  if (target === '/courses') return /^\/courses\/(new|\d+\/(edit|students))$/.test(path);
  return false;
}

export function navigate(path) {
  if (currentPath() === path) renderRoute();
  else location.hash = '#' + path;
}

function renderRoute() {
  // access 过期但 refresh 还在时继续渲染，接口 401 会自动换票
  if (!session.alive && !session.refreshToken) { renderGate(); return; }
  const claims = session.claims;
  const found = matchRoute(currentPath());

  if (!found) {
    if (currentPath() === '/') { navigate(LANDING[claims.role] || '/market'); return; }
    renderNotFound();
    return;
  }
  if (!found.route.roles.includes(claims.role)) {
    toast('当前身份打不开这个页面', 'warn');
    navigate(LANDING[claims.role] || '/market');
    return;
  }

  const page = h('div', { class: 'page' });
  clear(mainEl).append(page);
  markNav();
  document.title = `${navLabelFor(found.route.path)} · 选课台账`;

  found.route.view(page, {
    params: found.params,
    role: claims.role,
    session: claims,
    navigate
  });
}

function navLabelFor(path) {
  if (path === '/courses/new') return '新建课程';
  const nav = NAV[ROLE] || [];
  const hit = nav.find((n) => isActiveNav(n.path, path));
  return hit ? hit.label : '选课台账';
}

function renderNotFound() {
  clear(mainEl).append(h('div', { class: 'page' },
    h('div', { class: 'empty' },
      h('h2', { text: '这个地址没有页面' }),
      h('p', { text: '可能是链接过期，或者手输错了。回到你有权限的首页继续。' }),
      h('a', { class: 'btn btn--primary', href: '#' + (LANDING[ROLE] || '/market'), text: '回到首页' })
    )
  ));
}

function markNav() {
  const path = currentPath();
  const links = [...document.querySelectorAll('[data-nav]')];
  // 多个条目都可能命中（/courses 与 /courses/new），取最具体的那一条
  const hits = links
    .filter((a) => isActiveNav(a.getAttribute('data-nav'), path))
    .sort((a, b) => b.getAttribute('data-nav').length - a.getAttribute('data-nav').length);
  const winner = hits[0] || null;
  links.forEach((a) => {
    if (a === winner) a.setAttribute('aria-current', 'page');
    else a.removeAttribute('aria-current');
  });
}

/* --------------------------- 外壳 --------------------------- */

async function renderShell() {
  const claims = session.claims;
  ROLE = claims.role;
  const nav = NAV[claims.role] || [];

  const healthDot = h('span', { class: 'dot' });
  const healthText = h('span', { text: '数据库连通性检查中' });
  const healthWrap = h('div', {
    class: 'health', title: 'GET /health/db', role: 'status',
    style: 'cursor:pointer',
    onclick: () => checkHealth(healthDot, healthText)
  }, healthDot, healthText);

  const logout = h('button', {
    class: 'linkish', type: 'button', text: '退出登录',
    onclick: doLogout
  });

  const rail = h('aside', { class: 'rail' },
    h('div', { class: 'rail__head' },
      h('div', { class: 'wordmark' },
        h('span', { class: 'sealmark', 'aria-hidden': 'true', text: '选' }),
        h('div', null,
          h('strong', { text: '选课台账' }),
          h('span', { class: 'role', text: 'COURSE LEDGER' })
        )
      ),
      h('div', { class: 'rail__id' },
        h('b', { text: claims.username || '—' }),
        h('span', { text: `${roleLabel(claims.role)} · id ${claims.userId}` })
      )
    ),
    h('nav', { class: 'nav', 'aria-label': '主导航' },
      h('p', { class: 'nav__label', text: '台账' }),
      nav.map((item) => h('a', {
        href: '#' + item.path, 'data-nav': item.path, text: item.label
      }))
    ),
    h('div', { class: 'rail__foot' },
      healthWrap,
      logout
    )
  );

  const mobileNav = h('nav', { class: 'mobile-nav', 'aria-label': '移动端导航' },
    nav.map((item) => h('a', { href: '#' + item.path, 'data-nav': item.path, text: item.label }))
  );

  mainEl = h('main', { class: 'main', id: 'main' });
  clear(appRoot).append(
    h('a', { class: 'skip', href: '#main', text: '跳到主要内容' }),
    h('div', { class: 'shell' }, rail, mainEl),
    mobileNav
  );
  shellBuilt = true;
  checkHealth(healthDot, healthText);
  renderRoute();
}

async function checkHealth(dot, text) {
  try {
    const value = await api.healthDb();
    dot.className = 'dot dot--ok';
    text.textContent = value === 1 ? '数据库连通正常' : '数据库响应异常';
  } catch {
    dot.className = 'dot dot--bad';
    text.textContent = '数据库连不上';
  }
}

async function doLogout() {
  const token = session.token;
  const refreshToken = session.refreshToken;
  session.clear();
  try {
    if (token) {
      // 先补回两张令牌再调接口，让后端把 access 和 refresh 都写进黑名单
      session.setTokens(token, refreshToken);
      await api.logout();
    }
  } catch (err) {
    toast('本地已退出；服务端黑名单没写成功，旧令牌在过期前仍可能有效', 'warn', 5200);
  } finally {
    session.clear();
    renderGate();
  }
}

/* --------------------------- 登录门禁 --------------------------- */

function renderGate(notice) {
  shellBuilt = false;
  mainEl = null;
  let mode = 'login';

  const username = h('input', {
    id: 'g-user', type: 'text', autocomplete: 'username', required: true,
    placeholder: 'student01', value: ''
  });
  const password = h('input', {
    id: 'g-pass', type: 'password', autocomplete: 'current-password', required: true,
    placeholder: '至少 6 位'
  });
  const confirm = h('input', { id: 'g-pass2', type: 'password', autocomplete: 'new-password', placeholder: '再输一次' });
  const confirmField = h('div', { class: 'field', hidden: true },
    h('label', { for: 'g-pass2' }, '确认密码'), confirm
  );
  const errorBox = h('div', { class: 'form-alert', hidden: !notice, role: 'alert', text: notice || '' });
  const submit = h('button', { class: 'btn btn--primary', type: 'submit', style: 'width:100%', text: '登录' });
  const hintHost = h('div');

  function renderHint() {
    clear(hintHost).append(mode === 'register'
      ? h('p', { class: 'field__hint', text: '自助注册只能创建学生账号；教师与管理员由管理员在后台调整角色。' })
      : h('div', { class: 'field__hint', style: 'display:flex;gap:8px;flex-wrap:wrap;align-items:center' },
        '种子账号：',
        ['student01', 'teacher01', 'admin01'].map((name) => h('button', {
          class: 'linkish', type: 'button', text: name,
          onclick: () => { username.value = name; password.value = '123456'; password.focus(); }
        })),
        h('span', { class: 'dim', text: '（密码 123456）' })
      ));
  }
  renderHint();

  const tabLogin = h('button', { type: 'button', text: '登录', 'aria-selected': 'true' });
  const tabRegister = h('button', { type: 'button', text: '注册学生账号', 'aria-selected': 'false' });

  function showError(text) {
    errorBox.textContent = text;
    errorBox.hidden = false;
  }

  function setMode(next) {
    mode = next;
    const isRegister = mode === 'register';
    submit.textContent = isRegister ? '注册并登录' : '登录';
    confirmField.hidden = !isRegister;
    password.setAttribute('autocomplete', isRegister ? 'new-password' : 'current-password');
    tabLogin.setAttribute('aria-selected', String(!isRegister));
    tabRegister.setAttribute('aria-selected', String(isRegister));
    errorBox.hidden = true;
    renderHint();
    username.focus();
  }

  tabLogin.addEventListener('click', () => mode !== 'login' && setMode('login'));
  tabRegister.addEventListener('click', () => mode !== 'register' && setMode('register'));

  const form = h('form', {
    style: 'display:flex;flex-direction:column;gap:16px',
    onsubmit: async (e) => {
      e.preventDefault();
      errorBox.hidden = true;
      const isRegister = mode === 'register';
      const u = username.value.trim();
      const p = password.value;
      if (!u) { showError('用户名不能为空'); username.focus(); return; }
      if (!p || p.length < 6) { showError('密码至少 6 位（后端同样限制）'); password.focus(); return; }
      if (isRegister && p !== confirm.value) { showError('两次输入的密码不一致'); confirm.focus(); return; }

      submit.disabled = true;
      const label = submit.textContent;
      submit.textContent = isRegister ? '注册中…' : '登录中…';
      try {
        if (isRegister) await api.register(u, p);
        const tokens = await api.login(u, p);
        session.setTokens(tokens.accessToken, tokens.refreshToken);
        await api.me();
        toast(isRegister ? '注册成功，已按学生身份登录' : `欢迎回来，${u}`);
        await renderShell();
      } catch (err) {
        showError(err.message);
      } finally {
        submit.disabled = false;
        submit.textContent = label;
      }
    }
  },
    h('div', { class: 'field' }, h('label', { for: 'g-user' }, '用户名'), username),
    h('div', { class: 'field' }, h('label', { for: 'g-pass' }, '密码'), password),
    confirmField,
    errorBox,
    submit,
    hintHost
  );

  clear(appRoot).append(h('div', { class: 'gate' },
    h('section', { class: 'gate__face' },
      h('div', { class: 'gate__top' },
        h('span', { class: 'sealmark sealmark--lg', 'aria-hidden': 'true', text: '选' })
      ),
      h('div', null,
        h('h1', { class: 'gate__title' }, '选课', h('br'), '一张台账，', h('br'), '三个身份。'),
        h('p', { class: 'gate__lede' },
          '学生看名额、选课、退课；教师发布课程、看名单；管理员管用户、管时间窗、查日志。',
          '名额扣减、重复选课、时间冲突都由后端裁决，页面只负责把结果显示清楚。')
      ),
      h('div', { class: 'gate__foot' },
        h('div', null, '角色', h('b', { text: '3' })),
        h('div', null, '数据表', h('b', { text: '5' })),
        h('div', null, '接口', h('b', { text: '24' }))
      )
    ),
    h('section', { class: 'gate__form' },
      h('div', { class: 'wordmark' },
        h('span', { class: 'sealmark', 'aria-hidden': 'true', text: '账' }),
        h('div', null,
          h('strong', { text: '登录教务台账' }),
          h('span', { class: 'role', text: API_BASE || '同源 · 8080' })
        )
      ),
      h('div', { class: 'gate__switch', role: 'tablist', 'aria-label': '登录或注册' }, tabLogin, tabRegister),
      form
    )
  ));

  username.focus();
}

/* --------------------------- 启动 --------------------------- */

window.addEventListener('hashchange', () => {
  if (shellBuilt) renderRoute();
});

window.addEventListener('booking:unauthorized', (e) => {
  shellBuilt = false;
  renderGate(`${e.detail || '登录已失效，请重新登录'}。请重新登录。`);
});

async function boot() {
  // access 过期但 refresh 还有效时，api.me() 会触发自动换票，不用踢回登录页
  if (session.alive || session.refreshToken) {
    try {
      await api.me();
      await renderShell();
      return;
    } catch (err) {
      session.clear();
      renderGate('登录状态已失效，请重新登录。');
      return;
    }
  }
  session.clear();
  renderGate();
}

boot();
