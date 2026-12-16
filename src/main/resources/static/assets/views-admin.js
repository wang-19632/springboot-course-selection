/* ============================================================
   views-admin.js — 用户 / 全部选课记录 / 选课时间窗 / 操作日志 / 数据一致性
   ============================================================ */
import { api } from './api.js';
import {
  h, clear, fmt, pageHead, slip, table, loading, emptyState, errorPanel,
  textStamp, enrollStamp, toast, confirmDialog, pager, selectEl,
  toDateTimeInput, toApiDateTime, debounce, roleLabel
} from './ui.js';

const ROLE_OPTIONS = [
  { value: 'STUDENT', label: '学生' },
  { value: 'TEACHER', label: '教师' },
  { value: 'ADMIN', label: '管理员' }
];

/* ------------------------------------------------------------------
   用户管理
   ------------------------------------------------------------------ */
export function adminUsers(root, ctx) {
  const state = { page: 1, size: 10, role: '', keyword: '', total: 0, records: [] };
  const local = new Map();       // 记录本次会话里刚提交的状态，避免依赖可能缺省的回包字段
  const host = h('div');

  const search = h('input', { type: 'search', placeholder: '用户名或姓名', 'aria-label': '搜索用户', autocomplete: 'off' });
  const roleSel = selectEl([{ value: '', label: '全部角色' }, ...ROLE_OPTIONS], '', { 'aria-label': '按角色筛选' });
  const sizeSel = selectEl([10, 20, 50].map((n) => ({ value: String(n), label: `${n} 条/页` })), '10', { 'aria-label': '每页条数', class: 'w-sm' });

  const toolbar = h('div', { class: 'toolbar' },
    h('div', { class: 'searchbox' }, search),
    roleSel, sizeSel,
    h('button', { class: 'btn btn--quiet', type: 'button', text: '刷新', onclick: () => load() })
  );

  root.append(
    pageHead({
      title: '用户管理',
      sub: '改角色、启用禁用 · 不能操作自己的账户',
      tools: []
    }),
    toolbar,
    host
  );

  function statusOf(u) {
    if (local.has(u.id)) return local.get(u.id);
    const raw = u.status;
    if (raw === 1 || raw === '1') return 1;
    if (raw === 0 || raw === '0') return 0;
    return null;
  }

  function row(u) {
    const self = Number(u.id) === Number(ctx.session.userId);
    const status = statusOf(u);
    const login = u.username || null;
    const who = login || u.realName || ('id ' + u.id);
    const roleSelect = selectEl(ROLE_OPTIONS, u.role, {
      'aria-label': `修改 ${who} 的角色`,
      disabled: self,
      title: self ? '不能修改自己的角色' : '切换后立即生效'
    });
    roleSelect.addEventListener('change', async () => {
      const target = roleSelect.value;
      const ok = await confirmDialog({
        title: '改角色',
        lines: [`把 ${u.realName || who}（${login || '登录名未返回'}）的角色改为「${roleLabel(target)}」？`, '角色会影响该账号能访问的接口，旧 token 仍带旧角色，需要重新登录。'],
        confirmText: '改角色'
      });
      if (!ok) { roleSelect.value = u.role; return; }
      try {
        await api.changeUserRole(u.id, target);
        u.role = target;
        toast(`${who} 已改为${roleLabel(target)}`);
      } catch (err) {
        toast(err.message, 'err');
        roleSelect.value = u.role;
      }
    });

    const statusCell = h('div', { style: 'display:flex;align-items:center;gap:8px' });
    if (status === 1) statusCell.append(textStamp('启用', 'jade'));
    else if (status === 0) statusCell.append(textStamp('已禁用', 'seal'));
    else statusCell.append(h('span', {
      class: 'dim', style: 'font-size:11.5px',
      title: '这一版接口的 UserVO.status 为 null（String 收不下 Integer）',
      text: '未返回'
    }));

    const btn = (label, next, danger) => h('button', {
      class: 'btn btn--quiet btn--sm', type: 'button', text: label,
      disabled: self,
      title: self ? '不能操作自己的账户' : '',
      onclick: async () => {
        const ok = await confirmDialog({
          title: `${label}账号`,
          lines: [
            `${u.realName || who}（${login || '登录名未返回'}）`,
            next === 0 ? '禁用后，该账号手上的 token 会立刻失效（拦截器每次请求都查状态）。' : '启用后该账号可以重新登录。'
          ],
          confirmText: label,
          danger
        });
        if (!ok) return;
        try {
          await api.changeUserStatus(u.id, next);
          local.set(u.id, next);
          toast(`${who} 已${label}`);
          render();
        } catch (err) {
          toast(err.message, 'err');
        }
      }
    });

    const actions = h('div', { class: 'row-actions' });
    if (status === 1) actions.append(btn('禁用', 0, true));
    else if (status === 0) actions.append(btn('启用', 1, false));
    else actions.append(btn('启用', 1, false), btn('禁用', 0, true));

    return h('tr', { class: self ? 'is-dim' : '' },
      h('td', { class: 'cell-main' },
        h('div', { class: 'cell-title' },
          h('b', { text: u.realName || '未填姓名' }),
          h('span', { text: `${login || '登录名未返回'} · id ${u.id}${self ? ' · 你自己' : ''}` })
        )
      ),
      h('td', { 'data-label': '角色' }, roleSelect),
      h('td', { 'data-label': '状态' }, statusCell),
      h('td', { 'data-label': '注册时间', class: 'mono nowrap' }, fmt.shortDateTime(u.createdAt)),
      h('td', { 'data-label': '操作' }, actions)
    );
  }

  function render() {
    clear(host);
    if (!state.records.length) {
      host.append(emptyState({
        title: state.keyword || state.role ? '这组筛选没有用户' : '没有用户',
        desc: state.keyword || state.role
          ? '换个角色或关键词。用户名与姓名都参与模糊匹配。'
          : '注册过的学生、被创建的教师与管理员都会出现在这里。'
      }));
      return;
    }
    host.append(
      table([
        { label: '用户' },
        { label: '角色' },
        { label: '状态' },
        { label: '注册时间', className: 'num' },
        { label: '操作', className: 'num' }
      ], state.records.map(row)),
      pager({ page: state.page, size: state.size, total: state.total }, (p) => { state.page = p; load(); }),
      h('p', { class: 'note' },
        '账号状态由拦截器实时查库：禁用后旧 token 立刻 403，不用等过期，不用等 2 小时过期。',
        '改角色对旧 token 不生效（角色写在 payload 里），让对方重新登录即可。'
      )
    );
  }

  async function load() {
    clear(host).append(loading('读取用户'));
    try {
      const page = await api.users({ page: state.page, size: state.size, role: state.role, keyword: state.keyword });
      state.records = (page && page.records) || [];
      state.total = (page && page.total) || 0;
      state.page = Number(page && page.page) || state.page;
      render();
    } catch (err) {
      clear(host).append(errorPanel(err, load));
    }
  }

  search.addEventListener('input', debounce(() => {
    state.keyword = search.value.trim();
    state.page = 1;
    load();
  }, 340));
  roleSel.addEventListener('change', () => { state.role = roleSel.value; state.page = 1; load(); });
  sizeSel.addEventListener('change', () => { state.size = Number(sizeSel.value); state.page = 1; load(); });

  load();
}

/* ------------------------------------------------------------------
   全部选课记录
   ------------------------------------------------------------------ */
export function adminEnrollments(root, ctx) {
  const state = { page: 1, size: 10, total: 0, records: [] };
  const host = h('div');

  root.append(
    pageHead({ title: '选课记录', sub: '全量分页，含已退记录，按 id 倒序' }),
    host
  );

  function render() {
    clear(host);
    if (!state.records.length) {
      host.append(emptyState({
        title: '还没有选课记录',
        desc: '学生选课成功后，这里会出现 SELECTED 的记录；退课不会删行，只会变成 DROPPED。'
      }));
      return;
    }
    host.append(
      table([
        { label: '记录 id', className: 'num' },
        { label: '学生' },
        { label: '课程' },
        { label: '状态' },
        { label: '选课时间', className: 'num' }
      ], state.records.map((e) => h('tr', { class: e.status === 'DROPPED' ? 'is-dim' : '' },
        h('td', { 'data-label': '记录 id', class: 'mono num', text: String(e.enrollmentId ?? '—') }),
        h('td', { class: 'cell-main', 'data-label': '学生' },
          h('div', { class: 'cell-title' },
            h('b', { text: e.realName || '未填姓名' }),
            h('span', { text: e.username || '—' })
          )
        ),
        h('td', { 'data-label': '课程' },
          h('div', { class: 'cell-title' },
            h('b', { text: e.name || '—' }),
            h('span', { text: e.code || '' })
          )
        ),
        h('td', { 'data-label': '状态' }, enrollStamp(e.status)),
        h('td', { 'data-label': '选课时间', class: 'mono num', text: fmt.dateTime(e.createdAt) })
      ))),
      pager({ page: state.page, size: state.size, total: state.total }, (p) => { state.page = p; load(); }),
      h('p', { class: 'note' },
        '这个查询只取了 id、学生、课程、状态和时间，没有 studentId / courseId；',
        '需要定位某条记录时用记录 id。已退记录（DROPPED）保留在此，便于对账。'
      )
    );
  }

  async function load() {
    clear(host).append(loading('读取选课记录'));
    try {
      const page = await api.allEnrollments(state.page, state.size);
      state.records = (page && page.records) || [];
      state.total = (page && page.total) || 0;
      state.page = Number(page && page.page) || state.page;
      render();
    } catch (err) {
      clear(host).append(errorPanel(err, load));
    }
  }

  load();
}

/* ------------------------------------------------------------------
   选课时间窗
   ------------------------------------------------------------------ */
const CONFIG_LABEL = {
  current_semester: '当前选课学期',
  selection_open: '选课开放时间',
  selection_close: '选课截止时间',
  max_credits: '单学期最大学分'
};

export function adminConfig(root, ctx) {
  const host = h('div');
  root.append(
    pageHead({ title: '时间窗', sub: '只影响选课（enroll），退课（drop）不受时间窗限制' }),
    host
  );

  async function load() {
    clear(host).append(loading('读取配置'));
    let config;
    try {
      config = await api.config();
    } catch (err) {
      clear(host).append(errorPanel(err, load));
      return;
    }
    config = config || {};

    const openInput = h('input', {
      type: 'datetime-local', id: 'w-open', value: toDateTimeInput(config.selection_open),
      'aria-describedby': 'w-hint'
    });
    const closeInput = h('input', {
      type: 'datetime-local', id: 'w-close', value: toDateTimeInput(config.selection_close)
    });
    const alertBox = h('div', { class: 'form-alert', hidden: true, role: 'alert' });
    const submit = h('button', { class: 'btn btn--primary', type: 'submit', text: '保存时间窗' });

    const form = h('form', {
      onsubmit: async (e) => {
        e.preventDefault();
        alertBox.hidden = true;
        if (!openInput.value || !closeInput.value) {
          alertBox.textContent = '开始与结束时间都要填。';
          alertBox.hidden = false;
          return;
        }
        if (new Date(openInput.value) >= new Date(closeInput.value)) {
          alertBox.textContent = '开始时间不能晚于结束时间（后端也会挡）。';
          alertBox.hidden = false;
          return;
        }
        submit.disabled = true;
        try {
          await api.saveSelectionWindow(toApiDateTime(openInput.value), toApiDateTime(closeInput.value));
          toast('选课时间窗已保存');
          load();
        } catch (err) {
          alertBox.textContent = err.message;
          alertBox.hidden = false;
          submit.disabled = false;
        }
      }
    },
      alertBox,
      h('div', { class: 'form-grid' },
        h('div', { class: 'field' },
          h('label', { for: 'w-open' }, '选课开放时间', h('span', { class: 'req', text: '*' })),
          openInput,
          h('span', { class: 'field__hint', text: '早于这个时间，选课返回「选课尚未开始」' })
        ),
        h('div', { class: 'field' },
          h('label', { for: 'w-close' }, '选课截止时间', h('span', { class: 'req', text: '*' })),
          closeInput,
          h('span', { class: 'field__hint', text: '晚于这个时间，选课返回「选课已结束」' })
        )
      ),
      h('div', { class: 'form-actions' },
        submit,
        h('button', { class: 'btn btn--quiet', type: 'button', text: '重新读取', onclick: () => load() }),
        h('span', { class: 'dim', style: 'font-size:12px;margin-left:auto' }, '接口：PUT /admin/config/selection-window')
      )
    );

    const entries = Object.entries(config).sort((a, b) => a[0].localeCompare(b[0]));

    clear(host).append(
      form,
      h('section', { class: 'section' },
        h('div', { class: 'section__head' },
          h('h2', { text: '全部系统配置' }),
          h('p', { text: 'GET /admin/config 返回 key → value 的字符串表' })
        ),
        table([
          { label: '配置项' },
          { label: 'key', className: 'num' },
          { label: '值', className: 'num' }
        ], entries.map(([key, value]) => h('tr', null,
          h('td', { 'data-label': '配置项', text: CONFIG_LABEL[key] || '—' }),
          h('td', { 'data-label': 'key', class: 'mono num', text: key }),
          h('td', { 'data-label': '值', class: 'mono num', text: value })
        )))
      ),
      h('p', { class: 'note' },
        '时间窗只在一处生效：', h('b', { text: 'EnrollmentServiceImpl.assertSelectionOpen()' }),
        '。学生端没有读取时间窗的公开接口，所以选课前不会预判，只会在被拒时看到「选课尚未开始 / 选课已结束」。',
        '时间按服务器本地时区解释，格式必须是 ', h('b', { text: 'yyyy-MM-dd HH:mm:ss' }), '（页面已自动转换）。'
      )
    );
  }

  load();
}

/* ------------------------------------------------------------------
   操作日志
   ------------------------------------------------------------------ */
const LOG_ACTIONS = ['创建课程', '发布或者下架课程', '修改选课时间窗', '修改用户角色', '启用或禁用用户'];

export function adminLogs(root, ctx) {
  const state = { page: 1, size: 10, action: '', total: 0, records: [] };
  const host = h('div');
  const actionInput = h('input', {
    type: 'search', placeholder: '动作名（需精确匹配）', 'aria-label': '按动作筛选',
    list: 'log-actions', autocomplete: 'off'
  });
  const datalist = h('datalist', { id: 'log-actions' }, LOG_ACTIONS.map((a) => h('option', { value: a })));

  root.append(
    pageHead({ title: '操作日志', sub: '@OpLog 切面写入 · 成功与失败都记' }),
    h('div', { class: 'toolbar' },
      h('div', { class: 'searchbox' }, actionInput, datalist),
      h('button', { class: 'btn', type: 'button', text: '筛选', onclick: () => { state.action = actionInput.value.trim(); state.page = 1; load(); } }),
      h('button', { class: 'btn btn--quiet', type: 'button', text: '清空', onclick: () => { actionInput.value = ''; state.action = ''; state.page = 1; load(); } })
    ),
    host
  );

  function render() {
    clear(host);
    if (!state.records.length) {
      host.append(emptyState({
        title: state.action ? '没有匹配的日志' : '还没有日志',
        desc: state.action
          ? `动作名要精确匹配「${state.action}」。可用的动作：${LOG_ACTIONS.join('、')}。`
          : '建课、发布/下架、改角色、启用禁用、改时间窗都会留下记录。'
      }));
      return;
    }
    host.append(
      table([
        { label: '时间', className: 'num' },
        { label: '操作人' },
        { label: '动作' },
        { label: '方法' },
        { label: '结果', className: 'num' },
        { label: '耗时', className: 'num' },
        { label: 'traceId', className: 'num' }
      ], state.records.map((log) => h('tr', { class: log.success === 1 ? '' : 'is-dim' },
        h('td', { 'data-label': '时间', class: 'mono num nowrap', text: fmt.dateTime(log.createdAt) }),
        h('td', { 'data-label': '操作人' },
          h('div', { class: 'cell-title' },
            h('b', { style: 'font-size:13px', text: log.username || (log.userId != null ? `账号 ${log.userId}` : '—') }),
            h('span', { text: log.username && log.userId != null ? `id ${log.userId}` : '旧记录未记登录名' })
          )
        ),
        h('td', { 'data-label': '动作', text: log.action || '—' }),
        h('td', { 'data-label': '方法', class: 'mono', style: 'font-size:11.5px;color:var(--ink-2)' }, log.method || '—'),
        h('td', { 'data-label': '结果', class: 'num' }, log.success === 1 ? textStamp('成功', 'jade') : textStamp('失败', 'seal')),
        h('td', { 'data-label': '耗时', class: 'mono num', text: `${log.costMs ?? 0} ms` }),
        h('td', { 'data-label': 'traceId', class: 'mono num', style: 'font-size:11px;color:var(--ink-3)' },
          h('span', { title: log.traceId || '', text: log.traceId ? String(log.traceId).slice(0, 8) : '—' })
        )
      ))),
      pager({ page: state.page, size: state.size, total: state.total }, (p) => { state.page = p; load(); }),
      h('p', { class: 'note' },
        'traceId 与后端日志里的一一对应（响应头 ', h('b', { text: 'X-Trace-Id' }),
        ' 同值），排查线上问题时把 8 位前缀丢进日志搜索即可。'
      )
    );
  }

  async function load() {
    clear(host).append(loading('读取日志'));
    try {
      const page = await api.logs({ page: state.page, size: state.size, action: state.action });
      state.records = (page && page.records) || [];
      state.total = (page && page.total) || 0;
      state.page = Number(page && page.page) || state.page;
      render();
    } catch (err) {
      clear(host).append(errorPanel(err, load));
    }
  }

  load();
}

/* ------------------------------------------------------------------
   数据一致性诊断
   ------------------------------------------------------------------ */
export function adminDiagnostic(root, ctx) {
  const host = h('div');
  root.append(
    pageHead({
      title: '数据一致性',
      sub: 'course.enrolled 与 enrollment 中 SELECTED 行数对账',
      tools: [h('button', { class: 'btn btn--quiet', type: 'button', text: '重新体检', onclick: () => load() })]
    }),
    host
  );

  async function load() {
    clear(host).append(loading('体检中'));
    let rows;
    let health = null;
    try {
      rows = await api.consistency();
    } catch (err) {
      clear(host).append(errorPanel(err, load));
      return;
    }
    try {
      health = await api.healthDb();
    } catch {
      health = null;
    }

    clear(host);
    host.append(
      slip([
        { label: '不一致课程', value: String((rows || []).length), unit: '门' },
        { label: '数据库连通', value: health === 1 ? '正常' : '未知', text: true },
        { label: '对账口径', value: 'SELECTED 计数', text: true }
      ])
    );

    if (!rows || !rows.length) {
      host.append(emptyState({
        title: '全部对得上',
        desc: '没有一门课的 enrolled 和实际 SELECTED 记录数不一致 —— 说明条件更新与事务边界没有被绕开。'
      }));
    } else {
      host.append(
        table([
          { label: '课程', className: '' },
          { label: 'enrolled', className: 'num' },
          { label: '实际 SELECTED', className: 'num' },
          { label: '差异', className: 'num' }
        ], rows.map((c) => h('tr', null,
          h('td', { class: 'cell-main' },
            h('div', { class: 'cell-title' }, h('b', { text: c.name || '—' }), h('span', { text: `${c.code || ''} · id ${c.id}` }))
          ),
          h('td', { 'data-label': 'enrolled', class: 'mono num', text: String(c.enrolled) }),
          h('td', { 'data-label': '实际 SELECTED', class: 'mono num', text: String(c.actual) }),
          h('td', { 'data-label': '差异', class: 'mono num' },
            h('span', { style: 'color:var(--seal);font-weight:600', text: `${Number(c.enrolled) - Number(c.actual) > 0 ? '+' : ''}${Number(c.enrolled) - Number(c.actual)}` })
          )
        )))
      );
    }

    host.append(h('p', { class: 'note' },
      '这个接口（', h('b', { text: 'GET /diagnostic/enrolled-consistency' }),
      '）对每门课做 LEFT JOIN + GROUP BY，把 ', h('b', { text: 'enrolled' }),
      ' 与 COUNT(SELECTED) 相比，只返回不一致的行。出现差异通常意味着有人绕过条件更新直接 set 了 enrolled，',
      '或者事务里扣了名额但选课记录回滚了。'
    ));
  }

  load();
}
