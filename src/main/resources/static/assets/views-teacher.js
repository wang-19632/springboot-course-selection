/* ============================================================
   views-teacher.js — 课程维护（教师 / 管理员共用）、选课名单
   ============================================================ */
import { api } from './api.js';
import {
  h, clear, fmt, pageHead, slip, table, loading, emptyState, errorPanel,
  seatMeter, courseStamp, toast, confirmDialog, pager
} from './ui.js';
import { buildCourseForm } from './views-shared.js';

const NEXT_STATUS = {
  DRAFT: { to: 'PUBLISHED', label: '发布' },
  PUBLISHED: { to: 'CLOSED', label: '下架' },
  CLOSED: { to: 'PUBLISHED', label: '重新上架' }
};

/* ------------------------------------------------------------------
   课程列表
   ------------------------------------------------------------------ */
export function courseList(root, ctx) {
  const isAdmin = ctx.role === 'ADMIN';
  const host = h('div');

  root.append(
    pageHead({
      title: isAdmin ? '课程管理' : '我的课程',
      sub: isAdmin
        ? '管理员可维护全部课程 · 状态流转 DRAFT → PUBLISHED → CLOSED'
        : '只列你名下的课程 · 已发布课程只能改地点与容量',
      tools: [h('a', { class: 'btn btn--primary', href: '#/courses/new', text: '新建课程' })]
    }),
    host
  );

  async function load() {
    clear(host).append(loading('读取课程'));
    let list;
    try {
      list = await api.myCourses();
    } catch (err) {
      clear(host).append(errorPanel(err, load));
      return;
    }
    if (!list || !list.length) {
      clear(host).append(emptyState({
        title: isAdmin ? '系统里还没有课程' : '你还没有开课',
        desc: '新建课程后状态是 DRAFT（草稿），学生看不到；点「发布」之后才会出现在课程市场。',
        action: h('a', { class: 'btn btn--primary', href: '#/courses/new', text: '新建课程' })
      }));
      return;
    }

    const published = list.filter((c) => c.status === 'PUBLISHED').length;
    const enrolled = list.reduce((s, c) => s + Number(c.enrolled || 0), 0);
    const left = list.reduce((s, c) => s + Math.max(0, Number(c.capacity) - Number(c.enrolled)), 0);

    clear(host).append(
      slip([
        { label: '课程总数', value: String(list.length), unit: '门' },
        { label: '已发布', value: String(published), unit: '门' },
        { label: '选课人次', value: String(enrolled), unit: '人' },
        { label: '剩余名额', value: String(left), unit: '个' }
      ]),
      table(
        [
          { label: '课程' },
          ...(isAdmin ? [{ label: '教师' }] : []),
          { label: '上课时间' },
          { label: '学分', className: 'num' },
          { label: '名额', className: 'col-seat' },
          { label: '状态' },
          { label: '操作', className: 'num' }
        ],
        list.map((c) => courseRow(c, isAdmin, load)),
        { stack: true }
      ),
      h('p', { class: 'note' },
        '状态机是单向的：', h('b', { text: 'DRAFT → PUBLISHED → CLOSED' }),
        '，CLOSED 可以回到 PUBLISHED；任何跨级流转后端都会回 400。'
      )
    );
  }

  load();
}

function courseRow(c, isAdmin, reload) {
  const next = NEXT_STATUS[c.status];
  const actions = h('div', { class: 'row-actions' },
    h('a', { class: 'btn btn--quiet btn--sm', href: `#/courses/${c.id}/students`, text: '名单' }),
    h('a', { class: 'btn btn--quiet btn--sm', href: `#/courses/${c.id}/edit`, text: '编辑' })
  );

  if (next) {
    const btn = h('button', { class: 'btn btn--sm', type: 'button', text: next.label });
    btn.addEventListener('click', async () => {
      const detail = next.to === 'CLOSED'
        ? ['下架后学生看不到这门课，也无法再选；已选记录和名额保留。']
        : next.label === '发布'
          ? ['发布后课程会立刻出现在学生的课程市场里，可以开始选课。']
          : ['重新上架后，学生可以继续选这门课，名额沿用当前已选人数。'];
      const ok = await confirmDialog({
        title: `${next.label}《${c.name}》`,
        lines: [`当前状态：${c.status} → ${next.to}`, ...detail],
        confirmText: next.label,
        danger: next.to === 'CLOSED'
      });
      if (!ok) return;
      btn.disabled = true;
      try {
        await api.changeCourseStatus(c.id, next.to);
        toast(`《${c.name}》已${next.label === '重新上架' ? '重新上架' : next.label}，状态 ${next.to}`);
        reload();
      } catch (err) {
        toast(err.message, 'err');
        btn.disabled = false;
      }
    });
    actions.append(btn);
  }

  return h('tr', null,
    h('td', { class: 'cell-main' },
      h('div', { class: 'cell-title' },
        h('b', { text: c.name }),
        h('span', { text: `${c.code} · ${c.semester}` })
      )
    ),
    isAdmin ? h('td', { 'data-label': '教师', text: c.teacherName || '—' }) : null,
    h('td', { 'data-label': '上课时间', class: 'nowrap' },
      h('div', { class: 'cell-sub' },
        h('div', { class: 'mono', style: 'font-size:12.5px', text: fmt.slot(c) }),
        h('div', { class: 'dim', style: 'font-size:11.5px', text: c.location || '地点未定' })
      )
    ),
    h('td', { 'data-label': '学分', class: 'num mono', text: fmt.credit(c.credit) }),
    h('td', { 'data-label': '名额', class: 'col-seat' }, seatMeter(c.enrolled, c.capacity)),
    h('td', { 'data-label': '状态' }, courseStamp(c.status)),
    h('td', { 'data-label': '操作' }, actions)
  );
}

/* ------------------------------------------------------------------
   新建 / 编辑课程
   ------------------------------------------------------------------ */
export function courseEditor(root, ctx) {
  const id = ctx.params.id ? Number(ctx.params.id) : null;
  const isEdit = Boolean(id);
  const isAdmin = ctx.role === 'ADMIN';
  const host = h('div');

  root.append(
    h('nav', { class: 'crumb' },
      h('a', { href: '#/courses', text: isAdmin ? '课程管理' : '我的课程' }),
      h('span', { text: '/' }),
      h('span', { text: isEdit ? '编辑课程' : '新建课程' })
    ),
    pageHead({
      title: isEdit ? '编辑课程' : '新建课程',
      sub: isEdit ? '按当前状态决定哪些字段可改' : '新建后是草稿状态，发布后学生才看得到'
    }),
    host
  );

  async function boot() {
    clear(host).append(loading('准备表单'));
    let dto = null;
    let teachers = [];

    try {
      if (isEdit) {
        dto = await api.course(id);
        if (isAdmin && dto.teacherId) {
          teachers = [{ id: dto.teacherId, username: '', realName: dto.teacherName }];
        }
      } else if (isAdmin) {
        const [page, config] = await Promise.all([
          api.users({ role: 'TEACHER', size: 100 }),
          api.config().catch(() => ({}))
        ]);
        teachers = (page && page.records) || [];
        if (!dto) dto = { semester: config.current_semester || '' };
      }
    } catch (err) {
      clear(host).append(errorPanel(err, boot));
      return;
    }

    if (!isEdit && !dto) {
      dto = { semester: localStorage.getItem('booking.semester') || (isAdmin ? '' : '2026-2027-1') };
    }

    const alertBox = h('div', { class: 'form-alert', hidden: true, role: 'alert' });
    const showAlert = (message) => {
      alertBox.textContent = message;
      alertBox.hidden = !message;
      alertBox.scrollIntoView({ block: 'nearest', behavior: 'smooth' });
    };

    const form = buildCourseForm({ dto, role: ctx.role, teachers, mode: isEdit ? 'edit' : 'create' });
    const submit = h('button', {
      class: 'btn btn--primary', type: 'submit',
      text: isEdit ? '保存修改' : '创建为草稿'
    });

    const formEl = h('form', {
      novalidate: true,
      onsubmit: async (e) => {
        e.preventDefault();
        showAlert('');
        const payload = form.validate();
        if (!payload) {
          showAlert('表单里还有没填对的地方，标红的字段下面写了具体要求。');
          return;
        }
        submit.disabled = true;
        const original = submit.textContent;
        submit.textContent = '提交中…';
        try {
          if (isEdit) {
            await api.updateCourse(id, payload);
            toast(`《${payload.name}》已保存`);
          } else {
            const newId = await api.createCourse(payload);
            localStorage.setItem('booking.semester', payload.semester);
            toast(`已创建《${payload.name}》（id ${newId}），当前是草稿`);
          }
          ctx.navigate('/courses');
        } catch (err) {
          showAlert(err.message);
          submit.disabled = false;
          submit.textContent = original;
        }
      }
    },
      alertBox,
      form.node,
      h('div', { class: 'form-actions' },
        submit,
        h('a', { class: 'btn btn--quiet', href: '#/courses', text: '放弃修改' }),
        h('span', { class: 'dim', style: 'font-size:12px;margin-left:auto' },
          isEdit ? '接口：PUT /courses/' + id : '接口：POST /courses')
      )
    );

    clear(host).append(formEl);
  }

  boot();
}

/* ------------------------------------------------------------------
   选课名单
   ------------------------------------------------------------------ */
export function courseStudents(root, ctx) {
  const id = Number(ctx.params.id);
  const host = h('div');

  root.append(
    h('nav', { class: 'crumb' },
      h('a', { href: '#/courses', text: ctx.role === 'ADMIN' ? '课程管理' : '我的课程' }),
      h('span', { text: '/' }),
      h('span', { text: '选课名单' })
    ),
    pageHead({ title: '选课名单', sub: `课程 id ${id}` }),
    host
  );

  async function load() {
    clear(host).append(loading('读取名单'));
    try {
      const [course, students] = await Promise.all([api.course(id), api.courseStudents(id)]);
      const list = students || [];
      const head = root.querySelector('.page__head');
      if (head) {
        head.querySelector('h1').textContent = `${course.name} · 名单`;
        head.querySelector('.page__sub').textContent =
          `${course.code} · ${course.semester} · ${course.teacherName || '—'} · ${fmt.day(course.dayOfWeek)} ${fmt.time(course.startTime)}–${fmt.time(course.endTime)}`;
      }
      clear(host);
      if (!list.length) {
        host.append(emptyState({
          title: '还没有学生选这门课',
          desc: course.status === 'PUBLISHED'
            ? '课程已发布，学生选课后名单会出现在这里。'
            : '课程还没发布（或已下架），学生看不到它。'
        }));
        return;
      }
      host.append(
        slip([
          { label: '名单条数', value: String(list.length), unit: '条' },
          { label: '课程状态', value: course.status === 'PUBLISHED' ? '已发布' : course.status === 'DRAFT' ? '草稿' : '已下架', text: true },
          { label: '名额占用', value: `${course.enrolled} / ${course.capacity}`, unit: '人' }
        ]),
        table([
          { label: '学生 id' },
          { label: '登录名' },
          { label: '姓名' },
          { label: '选课时间', className: 'num' }
        ], list.map((s) => h('tr', null,
          h('td', { 'data-label': '学生 id', class: 'mono', text: String(s.studentId ?? '—') }),
          h('td', { 'data-label': '登录名', class: 'mono', text: s.username || '—' }),
          h('td', { 'data-label': '姓名', text: s.realName || '—' }),
          h('td', { 'data-label': '选课时间', class: 'mono num', text: fmt.dateTime(s.selectedAt) })
        ))),
        h('p', { class: 'note' },
          '名单按 course_id 全量取出、再 left join user，既没按状态过滤、也没返回状态字段，',
          '所以已退课的学生同样会出现在这里；真实在读人数以课程详情的 ', h('b', { text: 'enrolled' }), ' 为准。'
        )
      );
    } catch (err) {
      clear(host).append(errorPanel(err, load));
    }
  }

  load();
}

export { pager };
