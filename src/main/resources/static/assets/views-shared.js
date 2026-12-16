/* ============================================================
   views-shared.js — 课程表单与课程详情（学生/教师/管理员共用）
   ============================================================ */
import { api, ROLE_LABEL } from './api.js';
import {
  h, fmt, courseStamp, seatMeter, openDrawer, closeDrawer, loading, confirmDialog,
  selectEl, toApiTime, emptyState, toast
} from './ui.js';

const WEEK_OPTIONS = [
  { value: '1', label: '周一' }, { value: '2', label: '周二' }, { value: '3', label: '周三' },
  { value: '4', label: '周四' }, { value: '5', label: '周五' }, { value: '6', label: '周六' },
  { value: '7', label: '周日' }
];

/* ------------------------------------------------------------------
   课程表单：字段与 CourseSaveDTO 一一对应
   ------------------------------------------------------------------ */
export function buildCourseForm({ dto, role, teachers = [], mode }) {
  const isEdit = mode === 'edit';
  const locked = isEdit && dto && dto.status === 'PUBLISHED';
  const enrolled = Number(dto?.enrolled || 0);

  const control = (attrs) => h('input', { type: 'text', ...attrs });
  const inputs = {};

  const mkField = (name, label, node, { hint, required } = {}) => {
    inputs[name] = node;
    const err = h('span', { class: 'field__err', hidden: true });
    const wrap = h('div', { class: 'field' },
      h('label', { for: node.id }, label, required ? h('span', { class: 'req', text: '*' }) : null),
      node,
      err,
      hint ? h('span', { class: 'field__hint', text: hint }) : null
    );
    wrap._err = err;
    return wrap;
  };

  const codeInput = control({ id: 'f-code', value: dto?.code || '', maxlength: 30, placeholder: 'CS101', autocomplete: 'off' });
  const nameInput = control({ id: 'f-name', value: dto?.name || '', maxlength: 100, placeholder: '数据结构' });
  const creditInput = h('input', {
    id: 'f-credit', type: 'number', min: '0.5', max: '10', step: '0.5',
    value: dto && dto.credit != null ? fmt.credit(dto.credit) : '2'
  });
  const capInput = h('input', { id: 'f-capacity', type: 'number', min: '1', max: '500', step: '1', value: dto?.capacity != null ? String(dto.capacity) : '30' });
  const semesterInput = control({ id: 'f-semester', value: dto?.semester || '', placeholder: '2026-2027-1' });
  const daySelect = selectEl(WEEK_OPTIONS, dto?.dayOfWeek ?? 1, { id: 'f-day' });
  const startInput = h('input', { id: 'f-start', type: 'time', step: '300', value: fmt.time(dto?.startTime) === '—' ? '08:00' : fmt.time(dto.startTime) });
  const endInput = h('input', { id: 'f-end', type: 'time', step: '300', value: fmt.time(dto?.endTime) === '—' ? '09:40' : fmt.time(dto.endTime) });
  const locInput = control({ id: 'f-location', value: dto?.location || '', maxlength: 100, placeholder: '教学楼 A301' });

  let teacherSelect = null;
  if (role === 'ADMIN') {
    const options = [{ value: '', label: teachers.length ? '选择授课教师' : '没有可选教师' }]
      .concat(teachers.map((t) => ({ value: String(t.id), label: `${t.realName || t.username}（${t.username}）` })));
    teacherSelect = selectEl(options, dto?.teacherId ? String(dto.teacherId) : '', { id: 'f-teacher' });
    if (isEdit) teacherSelect.disabled = true;
  }

  const timeRow = h('div', { style: 'display:flex;align-items:center;gap:8px' },
    startInput, h('span', { class: 'dim', text: '至' }), endInput
  );

  const fieldNodes = [
    mkField('code', '课程编号', codeInput, { required: true, hint: '同一学期内唯一' }),
    mkField('name', '课程名称', nameInput, { required: true })
  ];
  if (teacherSelect) fieldNodes.push(mkField('teacherId', '授课教师', teacherSelect, { required: !isEdit }));
  fieldNodes.push(mkField('semester', '学期', semesterInput, { required: true, hint: '如 2026-2027-1' }));
  fieldNodes.push(mkField('credit', '学分', creditInput, { required: true, hint: '0.5 – 10' }));
  fieldNodes.push(mkField('capacity', '容量', capInput, {
    required: true,
    hint: isEdit ? `已选 ${enrolled} 人，容量不能低于此数` : '1 – 500'
  }));
  fieldNodes.push(mkField('dayOfWeek', '上课星期', daySelect, { required: true }));
  fieldNodes.push(mkField('time', '上课时间', timeRow, { required: true, hint: '结束时间必须晚于开始时间' }));
  inputs.time = startInput;
  fieldNodes.push(mkField('location', '上课地点', locInput, { hint: '可留空' }));

  const grid = h('div', { class: 'form-grid' }, fieldNodes);
  grid.lastElementChild.classList.add('span-2');

  const lockedNote = locked
    ? h('p', { class: 'form-note' }, '这门课已发布，按课程状态机只允许修改 ', h('b', { text: '地点' }), ' 与 ', h('b', { text: '容量' }), '；其余字段已锁定。')
    : null;

  if (locked) {
    [codeInput, nameInput, creditInput, semesterInput, daySelect, startInput, endInput].forEach((el) => {
      el.disabled = true;
    });
  }

  const setError = (name, message) => {
    const wrap = fieldNodes.find((n) => n._err && inputs[name] && n.contains(inputs[name]));
    if (!wrap) return;
    wrap._err.hidden = !message;
    wrap._err.textContent = message || '';
    const target = inputs[name];
    if (target && target.setAttribute) target.setAttribute('aria-invalid', message ? 'true' : 'false');
  };

  const clearErrors = () => {
    Object.keys(inputs).forEach((k) => setError(k, ''));
    if (teacherSelect) setError('teacherId', '');
  };

  const read = () => ({
    code: codeInput.value.trim(),
    name: nameInput.value.trim(),
    credit: creditInput.value === '' ? null : Number(creditInput.value),
    capacity: capInput.value === '' ? null : Number(capInput.value),
    semester: semesterInput.value.trim(),
    dayOfWeek: daySelect.value === '' ? null : Number(daySelect.value),
    startTime: toApiTime(startInput.value),
    endTime: toApiTime(endInput.value),
    location: locInput.value.trim(),
    ...(role === 'ADMIN' && !isEdit
      ? { teacherId: teacherSelect.value === '' ? null : Number(teacherSelect.value) }
      : {})
  });

  /** 客户端校验：口径与后端 DTO / service 一致，避免白跑一趟 */
  const validate = () => {
    clearErrors();
    const dtoOut = read();
    let firstBad = null;
    const bad = (name, msg) => {
      setError(name, msg);
      firstBad = firstBad || inputs[name];
    };

    if (!dtoOut.code) bad('code', '课程编号不能为空');
    else if (dtoOut.code.length > 30) bad('code', '课程编号最长 30 个字符');
    if (!dtoOut.name) bad('name', '课程名称不能为空');
    else if (dtoOut.name.length > 100) bad('name', '课程名称最长 100 个字符');
    if (role === 'ADMIN' && !isEdit && !dtoOut.teacherId) bad('teacherId', '管理员创建课程时必须指定授课教师');
    if (!dtoOut.semester) bad('semester', '学期不能为空');
    if (dtoOut.credit === null || Number.isNaN(dtoOut.credit)) bad('credit', '学分不能为空');
    else if (dtoOut.credit < 0.5 || dtoOut.credit > 10) bad('credit', '学分需在 0.5 到 10 之间');
    if (dtoOut.capacity === null || Number.isNaN(dtoOut.capacity)) bad('capacity', '容量不能为空');
    else if (dtoOut.capacity < 1 || dtoOut.capacity > 500) bad('capacity', '容量需在 1 到 500 之间');
    else if (!Number.isInteger(dtoOut.capacity)) bad('capacity', '容量必须是整数');
    else if (isEdit && dtoOut.capacity < enrolled) bad('capacity', `容量不能小于已选人数 ${enrolled}`);
    if (!dtoOut.startTime || !dtoOut.endTime) bad('time', '开始与结束时间都要填');
    else if (fmt.minutes(dtoOut.startTime, dtoOut.endTime) <= 0) bad('time', '开始时间要在结束时间之前');

    if (firstBad && firstBad.focus) firstBad.focus();
    return firstBad ? null : dtoOut;
  };

  return { node: h('div', null, lockedNote, grid), read, validate, clearErrors };
}

/* ------------------------------------------------------------------
   课程详情抽屉
   ------------------------------------------------------------------ */
export async function openCourseDetail(courseId, { role, selectedIds, onChanged } = {}) {
  const { body, drawer } = openDrawer({ title: '课程详情', meta: `id ${courseId}`, body: loading() });

  let course;
  try {
    course = await api.course(courseId);
  } catch (err) {
    body.replaceChildren(errorBody(err));
    return;
  }

  const title = drawer.querySelector('.drawer__head h2');
  if (title) title.textContent = course.name;

  const selected = selectedIds ? selectedIds.has(Number(course.id)) : false;
  const left = Math.max(0, Number(course.capacity) - Number(course.enrolled));

  body.replaceChildren(
    h('div', { style: 'display:flex;align-items:center;gap:10px;flex-wrap:wrap;margin-bottom:18px' },
      courseStamp(course.status, true),
      h('span', { class: 'mono dim', text: `${course.code} · ${course.semester}` })
    ),
    h('div', { style: 'margin:0 0 20px' }, seatMeter(course.enrolled, course.capacity)),
    h('dl', { class: 'defs' },
      h('dt', { text: '授课教师' }), h('dd', { text: course.teacherName || '—' }),
      h('dt', { text: '上课时间' }), h('dd', { class: 'mono', text: `${fmt.day(course.dayOfWeek)} ${fmt.time(course.startTime)}–${fmt.time(course.endTime)}` }),
      h('dt', { text: '上课地点' }), h('dd', { text: course.location || '—' }),
      h('dt', { text: '学分' }), h('dd', { class: 'mono', text: fmt.credit(course.credit) }),
      h('dt', { text: '容量' }), h('dd', { class: 'mono', text: `${course.enrolled} / ${course.capacity}（余 ${left}）` }),
      h('dt', { text: '创建时间' }), h('dd', { class: 'mono', text: fmt.dateTime(course.createdAt) })
    )
  );

  const foot = drawer.querySelector('.drawer__foot');
  if (foot) foot.remove();

  const actions = [];
  if (role === 'STUDENT') {
    const disabled = !selected && left <= 0;
    const btn = h('button', {
      class: selected ? 'btn btn--quiet' : 'btn btn--primary',
      type: 'button',
      disabled,
      text: selected ? '退课' : disabled ? '名额已满' : '选课'
    });
    actions.push(btn);
    btn.addEventListener('click', async () => {
      if (selected) {
        const ok = await confirmDialog({
          title: '确认退课',
          lines: [`《${course.name}》 ${fmt.day(course.dayOfWeek)} ${fmt.time(course.startTime)}–${fmt.time(course.endTime)}`, '退课后名额会立即释放，记录保留为「已退」。'],
          confirmText: '退课',
          danger: true
        });
        if (!ok) return;
      }
      btn.disabled = true;
      try {
        if (selected) {
          await api.drop(course.id);
          toast(`已退掉《${course.name}》`);
        } else {
          await api.enroll(course.id);
          toast(`已选上《${course.name}》，名额 -1`);
        }
        closeDrawer();
        onChanged && onChanged();
      } catch (err) {
        toast(err.message, 'err');
        btn.disabled = false;
      }
    });
    if (disabled) actions.push(h('a', { class: 'btn btn--quiet', href: '#/market', text: '看看别的课' }));
  }

  if (role === 'TEACHER' || role === 'ADMIN') {
    actions.push(h('a', { class: 'btn btn--quiet', href: `#/courses/${course.id}/students`, text: '选课名单', onclick: () => closeDrawer() }));
    actions.push(h('a', { class: 'btn', href: `#/courses/${course.id}/edit`, text: '编辑课程', onclick: () => closeDrawer() }));
  }

  if (actions.length) {
    drawer.append(h('div', { class: 'drawer__foot' }, actions));
  }
}

function errorBody(err) {
  return emptyState({
    title: err && err.status === 403 ? '没有权限' : '看不到这门课',
    desc: (err && err.message) || '课程可能已被下架或删除。'
  });
}

export { ROLE_LABEL };
