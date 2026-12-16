/* ============================================================
   ui.js — DOM 构造、格式化、以及抽屉/弹窗/轻提示
   ============================================================ */

/* --------------------------- DOM --------------------------- */

export function h(tag, attrs, ...children) {
  const el = document.createElement(tag);
  if (attrs) {
    for (const [key, value] of Object.entries(attrs)) {
      if (value === null || value === undefined || value === false) continue;
      if (key === 'class') el.className = value;
      else if (key === 'text') el.textContent = value;
      else if (key === 'html') el.innerHTML = value;
      else if (key === 'for') el.htmlFor = value;
      else if (key === 'dataset') Object.assign(el.dataset, value);
      else if (key.startsWith('on') && typeof value === 'function') {
        el.addEventListener(key.slice(2).toLowerCase(), value);
      } else if (key in el && typeof value !== 'string') {
        el[key] = value;
      } else if (key in el && (key === 'value' || key === 'disabled' || key === 'checked')) {
        el[key] = value;
      } else {
        el.setAttribute(key, value === true ? '' : value);
      }
    }
  }
  append(el, children);
  return el;
}

function append(el, children) {
  for (const child of children.flat(4)) {
    if (child === null || child === undefined || child === false) continue;
    el.append(child instanceof Node ? child : document.createTextNode(String(child)));
  }
}

export function frag(...children) {
  const f = document.createDocumentFragment();
  append(f, children);
  return f;
}

export function clear(el) {
  while (el.firstChild) el.removeChild(el.firstChild);
  return el;
}

/** 单选下拉，value 用字符串比较，避免 option.value 隐式转字符串踩坑 */
export function selectEl(options, value, attrs = {}) {
  const el = h('select', attrs);
  for (const opt of options) {
    const o = h('option', { value: opt.value, text: opt.label });
    el.append(o);
  }
  el.value = value === undefined || value === null ? '' : String(value);
  return el;
}

/* --------------------------- 格式化 --------------------------- */

const WEEK = ['', '周一', '周二', '周三', '周四', '周五', '周六', '周日'];

export const fmt = {
  /** "08:00:00" → "08:00" */
  time(v) {
    if (!v) return '—';
    return String(v).slice(0, 5);
  },
  /** "2026-12-01T09:00:00" → "2026-12-01 09:00" */
  dateTime(v) {
    if (!v) return '—';
    return String(v).replace('T', ' ').slice(0, 16);
  },
  /** 只到分钟，同年省略年份 */
  shortDateTime(v) {
    if (!v) return '—';
    const s = String(v).replace('T', ' ');
    return s.slice(5, 16);
  },
  day(n) {
    return WEEK[Number(n)] || '—';
  },
  /** 4.0 → 4；3.5 → 3.5 */
  credit(v) {
    if (v === null || v === undefined || v === '') return '—';
    return String(Number(v));
  },
  slot(course) {
    if (!course || !course.startTime) return '—';
    return `${WEEK[Number(course.dayOfWeek)] || ''} ${fmt.time(course.startTime)}–${fmt.time(course.endTime)}`;
  },
  /** 两个时间之间的分钟数 */
  minutes(start, end) {
    const toMin = (t) => {
      const [hh, mm] = String(t).split(':').map(Number);
      return hh * 60 + (mm || 0);
    };
    return Math.max(0, toMin(end) - toMin(start));
  },
  num(v) {
    return Number(v || 0).toLocaleString('zh-CN');
  }
};

/* --------------------------- 状态印章 --------------------------- */

const COURSE_STATUS = {
  DRAFT: { label: '草稿', kind: 'ink' },
  PUBLISHED: { label: '已发布', kind: 'jade' },
  CLOSED: { label: '已下架', kind: 'seal' }
};

const ENROLL_STATUS = {
  SELECTED: { label: '已选', kind: 'jade' },
  DROPPED: { label: '已退', kind: 'ink' }
};

export function courseStamp(status, big = false) {
  const meta = COURSE_STATUS[status] || { label: status || '未知', kind: 'ink' };
  return h('span', { class: `stamp stamp--${meta.kind}${big ? ' stamp--big' : ''}`, text: meta.label });
}

export function enrollStamp(status, big = false) {
  const meta = ENROLL_STATUS[status] || { label: status || '未知', kind: 'ink' };
  return h('span', { class: `stamp stamp--${meta.kind}${big ? ' stamp--big' : ''}`, text: meta.label });
}

export function textStamp(text, kind = 'ink') {
  return h('span', { class: `stamp stamp--${kind}`, text });
}

/** 名额计量：已选 / 容量 + 细条 */
export function seatMeter(enrolled, capacity) {
  const cap = Number(capacity) || 0;
  const used = Number(enrolled) || 0;
  const left = Math.max(0, cap - used);
  const pct = cap > 0 ? Math.min(100, (used / cap) * 100) : 100;
  const tight = left > 0 && left <= Math.max(3, Math.round(cap * 0.1));
  const cls = left <= 0 ? 'is-full' : tight ? 'is-tight' : '';
  return h('div', { class: 'seat' },
    h('div', { class: 'seat__num' },
      h('span', { text: String(used) }),
      h('em', { text: ' / ' + cap }),
      h('em', { text: left <= 0 ? ' · 已满' : ` · 余 ${left}`, style: left <= 0 ? 'color:var(--seal)' : '' })
    ),
    h('div', { class: 'seat__bar' }, used > 0 ? h('i', { class: cls, style: `width:${pct}%` }) : null)
  );
}

/* --------------------------- 页面构件 --------------------------- */

export function pageHead({ title, sub, tools = [] }) {
  return h('header', { class: 'page__head' },
    h('div', null,
      h('h1', { text: title }),
      sub ? h('p', { class: 'page__sub', html: sub }) : null
    ),
    tools.length ? h('div', { class: 'page__tools' }, tools) : null
  );
}

export function slip(items) {
  return h('dl', { class: 'slip' },
    items.map((it) => h('div', null,
      h('dt', { text: it.label }),
      h('dd', { class: it.text ? 'is-text' : '' },
        h('span', { text: it.value }),
        it.unit ? h('small', { text: it.unit }) : null
      )
    ))
  );
}

export function loading(text = '载入中') {
  return h('div', { class: 'loading', 'aria-busy': 'true' },
    text, h('i'), h('i'), h('i'));
}

export function emptyState({ title, desc, action }) {
  return h('div', { class: 'empty' },
    h('h2', { text: title }),
    desc ? h('p', { text: desc }) : null,
    action || null
  );
}

/** 统一的失败态：把后端 message 原样交给用户，并给一个重试入口 */
export function errorPanel(err, retry) {
  const message = (err && err.message) || '请求失败';
  return h('div', { class: 'empty', role: 'alert' },
    h('h2', { text: err && err.status === 403 ? '没有权限' : '没能取到数据' }),
    h('p', { text: message }),
    retry ? h('button', { class: 'btn btn--quiet', type: 'button', text: '重试', onclick: retry }) : null
  );
}

/** 先占位再替换：所有远程区块统一走这里，避免各页面各写一套 catch */
export async function loadBlock(host, loader, render) {
  clear(host).append(loading());
  try {
    const data = await loader();
    clear(host).append(render(data));
    return data;
  } catch (err) {
    clear(host).append(errorPanel(err, () => loadBlock(host, loader, render)));
    return null;
  }
}

export function pager({ page, size, total }, onGo) {
  const pageNo = Number(page) || 1;
  const pageSize = Number(size) || 10;
  const count = Number(total) || 0;
  const pages = Math.max(1, Math.ceil(count / pageSize));
  return h('div', { class: 'pager' },
    h('span', null,
      '共 ', h('b', { class: 'mono', text: String(count) }), ' 条 · 第 ',
      h('b', { class: 'mono', text: String(pageNo) }), ' / ', h('b', { class: 'mono', text: String(pages) }), ' 页'
    ),
    h('div', { class: 'pager__nav' },
      h('button', {
        class: 'btn btn--quiet btn--sm', type: 'button', disabled: pageNo <= 1,
        onclick: () => onGo(pageNo - 1), text: '上一页'
      }),
      h('button', {
        class: 'btn btn--quiet btn--sm', type: 'button', disabled: pageNo >= pages,
        onclick: () => onGo(pageNo + 1), text: '下一页'
      })
    )
  );
}

/** 台账表头：cols = [{label, className}] */
export function table(cols, rows, { stack = true } = {}) {
  return h('div', { class: 'table-wrap' },
    h('table', { class: 'ledger' + (stack ? ' ledger--stack' : '') },
      h('thead', null, h('tr', null, cols.map((c) => h('th', { class: c.className || '', text: c.label })))),
      h('tbody', null, rows)
    )
  );
}

/* --------------------------- 轻提示 --------------------------- */

export function toast(message, kind = 'ok', ttl = 3600) {
  const host = document.getElementById('toasts');
  if (!host) return;
  const node = h('div', { class: 'toast' + (kind === 'err' ? ' toast--err' : kind === 'warn' ? ' toast--warn' : ''), role: 'status' }, message);
  host.append(node);
  setTimeout(() => {
    node.style.transition = 'opacity .18s ease';
    node.style.opacity = '0';
    setTimeout(() => node.remove(), 200);
  }, ttl);
}

/* --------------------------- 确认弹窗 --------------------------- */

export function confirmDialog({ title, lines = [], confirmText = '确定', cancelText = '取消', danger = false }) {
  return new Promise((resolve) => {
    const dlg = h('dialog', { class: 'modal' },
      h('h2', { text: title }),
      lines.map((line) => h('p', { text: line })),
      h('div', { class: 'modal__actions' },
        h('button', { class: 'btn btn--quiet', type: 'button', text: cancelText, onclick: () => dlg.close('cancel') }),
        h('button', {
          class: 'btn ' + (danger ? 'btn--danger' : 'btn--primary'),
          type: 'button', text: confirmText, onclick: () => dlg.close('ok')
        })
      )
    );
    dlg.addEventListener('close', () => {
      const ok = dlg.returnValue === 'ok';
      dlg.remove();
      resolve(ok);
    });
    document.body.append(dlg);
    dlg.showModal();
    dlg.querySelector('.modal__actions .btn:last-child').focus();
  });
}

/* --------------------------- 侧边抽屉 --------------------------- */

let openDrawerState = null;

export function closeDrawer() {
  if (!openDrawerState) return;
  const s = openDrawerState;
  openDrawerState = null;
  s.scrim.classList.remove('is-open');
  s.drawer.classList.remove('is-open');
  document.removeEventListener('keydown', s.onKey);
  s.restoreFocus && s.restoreFocus.focus && s.restoreFocus.focus();
  setTimeout(() => {
    s.scrim.remove();
    s.drawer.remove();
  }, 220);
}

/**
 * @param {{title:string, meta?:string, body:Node|string, actions?:Node[]}} opts
 */
export function openDrawer({ title, meta, body, actions = [] }) {
  closeDrawer();
  const restoreFocus = document.activeElement;
  const scrim = h('div', { class: 'scrim', onclick: () => closeDrawer() });
  const bodyEl = h('div', { class: 'drawer__body' }, body);
  const closeBtn = h('button', {
    class: 'btn btn--quiet btn--sm', type: 'button', text: '关闭',
    'aria-label': '关闭详情', onclick: () => closeDrawer()
  });
  const drawer = h('aside', {
    class: 'drawer', role: 'dialog', 'aria-modal': 'true', 'aria-label': title
  },
    h('div', { class: 'drawer__head' },
      h('div', null,
        h('h2', { text: title }),
        meta ? h('p', { class: 'page__sub', style: 'margin:4px 0 0', text: meta }) : null
      ),
      closeBtn
    ),
    bodyEl,
    actions.length ? h('div', { class: 'drawer__foot' }, actions) : null
  );

  const onKey = (e) => {
    if (e.key === 'Escape') closeDrawer();
    if (e.key === 'Tab') {
      const focusable = drawer.querySelectorAll('button, [href], input, select, textarea, [tabindex]:not([tabindex="-1"])');
      if (!focusable.length) return;
      const first = focusable[0];
      const last = focusable[focusable.length - 1];
      if (e.shiftKey && document.activeElement === first) { e.preventDefault(); last.focus(); }
      else if (!e.shiftKey && document.activeElement === last) { e.preventDefault(); first.focus(); }
    }
  };

  document.body.append(scrim, drawer);
  document.addEventListener('keydown', onKey);
  openDrawerState = { scrim, drawer, onKey, restoreFocus };
  requestAnimationFrame(() => {
    scrim.classList.add('is-open');
    drawer.classList.add('is-open');
  });
  closeBtn.focus();

  return { body: bodyEl, drawer };
}

/* --------------------------- 小工具 --------------------------- */

/** 把 "2026-12-01 00:00:00" / "2026-12-01T00:00:00" 变成 datetime-local 的 value */
export function toDateTimeInput(value) {
  if (!value) return '';
  const s = String(value).replace(' ', 'T');
  return s.slice(0, 16);
}

/** datetime-local 的 value 补齐成后端 LocalDateTime 能解析的 ISO 串 */
export function toApiDateTime(value) {
  if (!value) return '';
  const s = String(value).trim().replace(' ', 'T');
  if (s.length === 16) return s + ':00';
  if (s.length === 19) return s;
  return s + 'T00:00:00';
}

/** "08:00" → "08:00:00" */
export function toApiTime(value) {
  if (!value) return '';
  return String(value).length === 5 ? String(value) + ':00' : String(value);
}

export function debounce(fn, wait = 320) {
  let timer = 0;
  return (...args) => {
    clearTimeout(timer);
    timer = setTimeout(() => fn(...args), wait);
  };
}

export function roleLabel(role) {
  return { STUDENT: '学生', TEACHER: '教师', ADMIN: '管理员' }[role] || role || '—';
}
