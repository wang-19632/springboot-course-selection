/* ============================================================
   api.js — 与后端契约的唯一出口
   后端统一返回 { code, message, data }；code === 0 为成功。
   分页返回 { total, page, size, records }。

   双令牌：access 30 分钟带在 Authorization 里；过期收到 401 时
   自动用 refresh 调 /auth/refresh 换新 access，并重试原请求一次。
   ============================================================ */

const TOKEN_KEY = 'booking.token';
const REFRESH_KEY = 'booking.refresh';
const API_KEY = 'booking.api';
const DEFAULT_TIMEOUT = 15000;

/** 同源部署（Spring Boot static）时为空串；也可用 ?api=http://host:8080 覆盖 */
export const API_BASE = (() => {
  const fromQuery = new URLSearchParams(location.search).get('api');
  if (fromQuery) {
    localStorage.setItem(API_KEY, fromQuery);
    return fromQuery.replace(/\/+$/, '');
  }
  const saved = localStorage.getItem(API_KEY);
  if (saved) return saved.replace(/\/+$/, '');
  return location.protocol === 'file:' ? 'http://localhost:8080' : '/api';
})();

/* --------------------------- 令牌 --------------------------- */

function base64UrlDecode(input) {
  const pad = input.replace(/-/g, '+').replace(/_/g, '/');
  const padded = pad + '==='.slice((pad.length + 3) % 4);
  const binary = atob(padded);
  const bytes = Uint8Array.from(binary, (c) => c.charCodeAt(0));
  return new TextDecoder().decode(bytes);
}

/** 只读解码 JWT 载荷，用于取 UserId / UserName / Role / exp；校验仍由后端负责 */
export function decodeClaims(token) {
  try {
    const part = token.split('.')[1];
    if (!part) return null;
    const payload = JSON.parse(base64UrlDecode(part));
    return {
      userId: payload.UserId ?? null,
      username: payload.UserName ?? '',
      role: payload.Role ?? '',
      exp: payload.exp ? payload.exp * 1000 : 0
    };
  } catch {
    return null;
  }
}

export const session = {
  get token() {
    return localStorage.getItem(TOKEN_KEY) || '';
  },
  set token(value) {
    if (value) localStorage.setItem(TOKEN_KEY, value);
    else localStorage.removeItem(TOKEN_KEY);
  },
  get refreshToken() {
    return localStorage.getItem(REFRESH_KEY) || '';
  },
  set refreshToken(value) {
    if (value) localStorage.setItem(REFRESH_KEY, value);
    else localStorage.removeItem(REFRESH_KEY);
  },
  /** 一次写入两张令牌 */
  setTokens(accessToken, refreshToken) {
    this.token = accessToken;
    this.refreshToken = refreshToken;
  },
  clear() {
    localStorage.removeItem(TOKEN_KEY);
    localStorage.removeItem(REFRESH_KEY);
  },
  get claims() {
    const t = this.token;
    return t ? decodeClaims(t) : null;
  },
  get alive() {
    const c = this.claims;
    return Boolean(c && c.userId && (!c.exp || c.exp > Date.now()));
  }
};

/* --------------------------- 错误 --------------------------- */

export class ApiError extends Error {
  constructor(code, message, status) {
    super(message || '请求失败');
    this.name = 'ApiError';
    this.code = code;
    this.status = status;
  }
}

/* --------------------------- 请求 --------------------------- */

function buildUrl(path, query) {
  let url = API_BASE + path;
  if (query) {
    const usable = Object.entries(query).filter(([, v]) => v !== undefined && v !== null && v !== '');
    if (usable.length) url += '?' + new URLSearchParams(usable).toString();
  }
  return url;
}

/* --------------------------- 自动刷新 --------------------------- */

let refreshing = null;

/**
 * 用 refresh 换新 access；并发多个 401 共用同一次刷新（单飞）。
 * 直接用 fetch 而不走 request()，避免刷新失败时递归刷新。
 */
function refreshTokens() {
  if (refreshing) return refreshing;
  const refreshToken = session.refreshToken;
  if (!refreshToken) return Promise.resolve(false);

  refreshing = (async () => {
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), DEFAULT_TIMEOUT);
    try {
      const res = await fetch(buildUrl('/auth/refresh'), {
        method: 'POST',
        headers: { Accept: 'application/json', 'Content-Type': 'application/json' },
        body: JSON.stringify({ refreshToken }),
        signal: controller.signal
      });
      const payload = await res.json().catch(() => null);
      if (!res.ok || !payload || payload.code !== 0) return false;
      session.setTokens(payload.data.accessToken, payload.data.refreshToken);
      return true;
    } catch {
      return false;
    } finally {
      clearTimeout(timer);
      refreshing = null;
    }
  })();

  return refreshing;
}

async function request(path, { method = 'GET', body, query, retried = false } = {}) {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), DEFAULT_TIMEOUT);
  const headers = { Accept: 'application/json' };
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  if (session.token) headers.Authorization = 'Bearer ' + session.token;

  let res;
  try {
    res = await fetch(buildUrl(path, query), {
      method,
      headers,
      body: body === undefined ? undefined : JSON.stringify(body),
      signal: controller.signal
    });
  } catch (e) {
    clearTimeout(timer);
    const offline = e && e.name === 'AbortError'
      ? '请求超时（15 秒）'
      : '连不上后端服务，请确认 Spring Boot 已在 8080 端口启动';
    throw new ApiError(-1, offline, 0);
  }
  clearTimeout(timer);

  const raw = await res.text();
  let payload = null;
  if (raw) {
    try {
      payload = JSON.parse(raw);
    } catch {
      payload = null;
    }
  }

  if (res.status === 401) {
    const message = (payload && payload.message) || '登录已失效，请重新登录';
    // access 过期：先静默换一张新的，成功就重试原请求一次
    if (!retried && path !== '/auth/refresh' && await refreshTokens()) {
      return request(path, { method, body, query, retried: true });
    }
    session.clear();
    window.dispatchEvent(new CustomEvent('booking:unauthorized', { detail: message }));
    throw new ApiError(401, message, 401);
  }

  if (!res.ok || !payload || payload.code !== 0) {
    const message = (payload && payload.message)
      || (res.status === 429 ? '操作太频繁，请稍后再试' : `请求失败（HTTP ${res.status}）`);
    throw new ApiError(payload ? payload.code : res.status, message, res.status);
  }

  return payload.data;
}

/* --------------------------- 接口清单 --------------------------- */

export const api = {
  /* 认证 */
  login: (username, password) =>
    request('/auth/login', { method: 'POST', body: { username, password } }),
  register: (username, password) =>
    request('/auth/register', { method: 'POST', body: { username, password } }),
  me: () => request('/auth/me'),
  logout: () =>
    request('/auth/logout', { method: 'POST', body: { refreshToken: session.refreshToken } }),

  /* 课程 */
  market: (keyword) => request('/courses', { query: { keyword } }),
  course: (id) => request(`/courses/${id}`),
  createCourse: (dto) => request('/courses', { method: 'POST', body: dto }),
  updateCourse: (id, dto) => request(`/courses/${id}`, { method: 'PUT', body: dto }),
  changeCourseStatus: (id, status) =>
    request(`/courses/${id}/status`, { method: 'PATCH', body: { status } }),
  myCourses: () => request('/courses/mine'),
  courseStudents: (id) => request(`/courses/${id}/students`),

  /* 选课 */
  enroll: (courseId) => request(`/enrollments/${courseId}`, { method: 'POST' }),
  drop: (courseId) => request(`/enrollments/${courseId}`, { method: 'DELETE' }),
  myEnrollments: () => request('/enrollments/mine'),

  /* 管理员 */
  users: ({ page = 1, size = 10, role, keyword } = {}) =>
    request('/admin/users', { query: { page, size, role, keyword } }),
  changeUserRole: (id, role) =>
    request(`/admin/users/${id}/role`, { method: 'PATCH', body: { role } }),
  changeUserStatus: (id, status) =>
    request(`/admin/users/${id}/status`, { method: 'PATCH', body: { status } }),
  allEnrollments: (page = 1, size = 10) =>
    request('/admin/enrollments', { query: { page, size } }),
  config: () => request('/admin/config'),
  saveSelectionWindow: (open, close) =>
    request('/admin/config/selection-window', { method: 'PUT', body: { open, close } }),
  logs: ({ page = 1, size = 10, action } = {}) =>
    request('/admin/logs', { query: { page, size, action } }),

  /* 运维 */
  consistency: () => request('/diagnostic/enrolled-consistency'),
  healthDb: () => request('/health/db')
};

export const ROLE_LABEL = {
  STUDENT: '学生',
  TEACHER: '教师',
  ADMIN: '管理员'
};
