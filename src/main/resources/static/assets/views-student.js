/* ============================================================
   views-student.js — 课程市场 / 我的课表
   ============================================================ */
import { api } from './api.js';
import {
  h, clear, fmt, pageHead, slip, loading, emptyState, errorPanel, seatMeter,
  textStamp, enrollStamp, toast, confirmDialog, debounce
} from './ui.js';
import { openCourseDetail } from './views-shared.js';

const WEEK_ORDER = [1, 2, 3, 4, 5, 6, 7];

function toMin(t) {
  const [hh, mm] = String(t || '00:00').split(':').map(Number);
  return hh * 60 + (mm || 0);
}

function overlap(aStart, aEnd, bStart, bEnd) {
  return toMin(aStart) < toMin(bEnd) && toMin(bStart) < toMin(aEnd);
}

/* ------------------------------------------------------------------
   课程市场
   ------------------------------------------------------------------ */
export function studentMarket(root, ctx) {
  const state = { keyword: '', courses: [], selected: new Map() };

  const slipHost = h('div');
  const listHost = h('div');
  const search = h('input', {
    type: 'search', placeholder: '搜索课程名或课程编号', 'aria-label': '搜索课程',
    autocomplete: 'off'
  });
  const countHint = h('span', { class: 'dim', style: 'font-size:12px' });

  const toolbar = h('div', { class: 'toolbar' },
    h('div', { class: 'searchbox' }, search),
    countHint,
    h('button', {
      class: 'btn btn--quiet', type: 'button', text: '刷新',
      onclick: () => load()
    })
  );

  root.append(
    pageHead({
      title: '课程市场',
      sub: '只显示已发布课程 · 名额与冲突由后端最终裁决',
      tools: [h('a', { class: 'btn btn--quiet', href: '#/schedule', text: '我的课表' })]
    }),
    slipHost,
    toolbar,
    listHost
  );

  function selected() {
    return state.selected.size;
  }

  function renderSlip() {
    const mine = [...state.selected.values()];
    const credits = mine.reduce((sum, e) => sum + Number(e.credit || 0), 0);
    const minutes = mine.reduce((sum, e) => sum + fmt.minutes(e.startTime, e.endTime), 0);
    clear(slipHost).append(slip([
      { label: '已选课程', value: String(mine.length), unit: '门' },
      { label: '已选学分', value: String(Number(credits.toFixed(1))), unit: '分' },
      { label: '每周课时', value: String(Number((minutes / 60).toFixed(1))), unit: '小时' },
      { label: '市场可选', value: String(state.courses.filter((c) => Number(c.capacity) - Number(c.enrolled) > 0).length), unit: '门' }
    ]));
  }

  function conflictsOf(course) {
    const hits = [];
    for (const e of state.selected.values()) {
      if (Number(e.courseId) === Number(course.id)) continue;
      if (Number(e.dayOfWeek) !== Number(course.dayOfWeek)) continue;
      if (overlap(e.startTime, e.endTime, course.startTime, course.endTime)) hits.push(e.name);
    }
    return hits;
  }

  function actionCell(course) {
    const id = Number(course.id);
    const enr = state.selected.get(id);
    if (enr) {
      return h('div', { class: 'row-actions' },
        enrollStamp('SELECTED'),
        h('button', {
          class: 'btn btn--quiet btn--sm', type: 'button', text: '退课',
          onclick: (e) => { e.stopPropagation(); dropCourse(course); }
        })
      );
    }
    const left = Number(course.capacity) - Number(course.enrolled);
    if (left <= 0) {
      return h('div', { class: 'row-actions' }, textStamp('名额已满', 'seal'));
    }
    const conflict = conflictsOf(course);
    if (conflict.length) {
      return h('div', { class: 'row-actions' },
        h('span', {
          class: 'stamp stamp--amber',
          title: `与《${conflict.join('》《')}》时间重叠`,
          text: '时间冲突'
        }),
        h('button', { class: 'btn btn--quiet btn--sm', type: 'button', disabled: true, text: '选课' })
      );
    }
    return h('div', { class: 'row-actions' },
      h('button', {
        class: 'btn btn--primary btn--sm', type: 'button', text: '选课',
        onclick: (e) => { e.stopPropagation(); enrollCourse(course, e.currentTarget); }
      })
    );
  }

  function row(course) {
    const tr = h('tr', { style: 'cursor:pointer' },
      h('td', { class: 'cell-main' },
        h('div', { class: 'cell-title' },
          h('b', { text: course.name }),
          h('span', { text: `${course.code} · ${course.semester}` })
        )
      ),
      h('td', { 'data-label': '教师', text: course.teacherName || '—' }),
      h('td', { 'data-label': '上课时间', class: 'nowrap' },
        h('div', { class: 'cell-sub' },
          h('div', { class: 'mono', style: 'font-size:12.5px', text: `${fmt.day(course.dayOfWeek)} ${fmt.time(course.startTime)}–${fmt.time(course.endTime)}` }),
          h('div', { class: 'dim', style: 'font-size:11.5px', text: course.location || '地点未定' })
        )
      ),
      h('td', { 'data-label': '学分', class: 'num mono', text: fmt.credit(course.credit) }),
      h('td', { 'data-label': '名额', class: 'col-seat' }, seatMeter(course.enrolled, course.capacity)),
      h('td', { 'data-label': '操作' }, actionCell(course))
    );
    tr.addEventListener('click', (e) => {
      if (e.target.closest('button, a')) return;
      openCourseDetail(course.id, {
        role: 'STUDENT', selectedIds: new Set(state.selected.keys()), onChanged: load
      });
    });
    return tr;
  }

  function renderList() {
    const list = state.courses;
    countHint.textContent = `共 ${list.length} 门`;
    clear(listHost);
    if (!list.length) {
      listHost.append(emptyState({
        title: state.keyword ? '没有匹配的课程' : '市场里还没有已发布的课程',
        desc: state.keyword
          ? `换个关键词试试；当前搜的是「${state.keyword}」，后端按课程名与课程编号做模糊匹配。`
          : '教师发布课程后会出现在这里；如果刚发布，列表最多有 60 秒缓存。',
        action: state.keyword
          ? h('button', {
            class: 'btn btn--quiet', type: 'button', text: '清空搜索',
            onclick: () => { search.value = ''; state.keyword = ''; load(); }
          })
          : h('button', { class: 'btn btn--quiet', type: 'button', text: '重新载入', onclick: () => load() })
      }));
      return;
    }
    listHost.append(
      h('div', { class: 'table-wrap' },
        h('table', { class: 'ledger ledger--stack' },
          h('thead', null, h('tr', null,
            h('th', { text: '课程' }), h('th', { text: '教师' }), h('th', { text: '上课时间' }),
            h('th', { class: 'num', text: '学分' }), h('th', { class: 'col-seat', text: '名额' }), h('th', { class: 'num', text: '操作' })
          )),
          h('tbody', null, list.map(row))
        )
      ),
      h('p', { class: 'note' },
        '点一行看课程详情。选课按钮在本地先挡掉「与已选课程时间重叠」「名额已满」两种情况，',
        '最终仍以后端的条件更新与唯一索引为准；课程列表缓存 60 秒，选课/退课成功后本页名额就地增减，不重取缓存。'
      )
    );
  }

  async function enrollCourse(course, btn) {
    if (btn) btn.disabled = true;
    try {
      await api.enroll(course.id);
      toast(`已选上《${course.name}》，名额 -1`);
      course.enrolled = Number(course.enrolled) + 1;
      await refreshMine();
    } catch (err) {
      toast(err.message, 'err');
      if (btn) btn.disabled = false;
      if (err.status === 400) load();
    }
  }

  async function dropCourse(course) {
    const ok = await confirmDialog({
      title: '确认退课',
      lines: [
        `《${course.name}》 ${fmt.day(course.dayOfWeek)} ${fmt.time(course.startTime)}–${fmt.time(course.endTime)}`,
        '退课会立即释放名额，选课记录保留为「已退」，重新选课时复用同一行记录。'
      ],
      confirmText: '退课', danger: true
    });
    if (!ok) return;
    try {
      await api.drop(course.id);
      toast(`已退掉《${course.name}》`);
      course.enrolled = Math.max(0, Number(course.enrolled) - 1);
      await refreshMine();
    } catch (err) {
      toast(err.message, 'err');
    }
  }

  async function refreshMine() {
    const mine = await api.myEnrollments();
    state.selected = new Map(mine.map((e) => [Number(e.courseId), e]));
    renderSlip();
    renderList();
  }

  async function load() {
    clear(listHost).append(loading('读取课程'));
    try {
      const [courses, mine] = await Promise.all([api.market(state.keyword), api.myEnrollments()]);
      state.courses = courses || [];
      state.selected = new Map((mine || []).map((e) => [Number(e.courseId), e]));
      renderSlip();
      renderList();
    } catch (err) {
      clear(listHost).append(errorPanel(err, load));
    }
  }

  search.addEventListener('input', debounce(() => {
    state.keyword = search.value.trim();
    load();
  }, 340));

  clear(slipHost).append(slip([
    { label: '已选课程', value: '—', unit: '门' },
    { label: '已选学分', value: '—', unit: '分' },
    { label: '每周课时', value: '—', unit: '小时' },
    { label: '市场可选', value: '—', unit: '门' }
  ]));
  load();
}

/* ------------------------------------------------------------------
   我的课表
   ------------------------------------------------------------------ */
export function studentSchedule(root, ctx) {
  const host = h('div');

  root.append(
    pageHead({
      title: '我的课表',
      sub: '按星期与上课时间排序 · 点击课程看详情',
      tools: [h('a', { class: 'btn btn--primary', href: '#/market', text: '去选课' })]
    }),
    host
  );

  async function load() {
    clear(host).append(loading('排课表'));
    let list;
    try {
      list = await api.myEnrollments();
    } catch (err) {
      clear(host).append(errorPanel(err, load));
      return;
    }
    if (!list || !list.length) {
      clear(host).append(emptyState({
        title: '课表还是空的',
        desc: '去课程市场挑一门课。选课成功后这里会按星期和时间自动排好。',
        action: h('a', { class: 'btn btn--primary', href: '#/market', text: '去课程市场' })
      }));
      return;
    }
    clear(host);
    host.append(scheduleSlip(list), timetable(list), agenda(list), note(list));
  }

  load();
}

function scheduleSlip(list) {
  const credits = list.reduce((s, e) => s + Number(e.credit || 0), 0);
  const minutes = list.reduce((s, e) => s + fmt.minutes(e.startTime, e.endTime), 0);
  const days = new Set(list.map((e) => Number(e.dayOfWeek)));
  return slip([
    { label: '在修课程', value: String(list.length), unit: '门' },
    { label: '学分合计', value: String(Number(credits.toFixed(1))), unit: '分' },
    { label: '每周课时', value: String(Number((minutes / 60).toFixed(1))), unit: '小时' },
    { label: '占用天数', value: String(days.size), unit: '天' }
  ]);
}

function timetable(list) {
  const starts = list.map((e) => toMin(e.startTime));
  const ends = list.map((e) => toMin(e.endTime));
  const startHour = Math.max(0, Math.min(8, Math.floor(Math.min(...starts) / 60)));
  const endHour = Math.min(24, Math.max(18, Math.ceil(Math.max(...ends) / 60)));
  const span = (endHour - startHour) * 60;
  const hours = endHour - startHour;

  const body = h('div', { class: 'tt__body', style: `--hours:${hours}` });
  body.append(h('div', {
    class: 'tt__weekend',
    style: `left:${(5 / 7) * 100}%;width:${(2 / 7) * 100}%`
  }));
  for (let hour = startHour; hour <= endHour; hour += 1) {
    body.append(h('span', {
      class: 'tt__hour',
      style: `top:${((hour - startHour) * 60 / span) * 100}%`,
      text: `${String(hour).padStart(2, '0')}:00`
    }));
  }

  for (const e of list) {
    const top = ((toMin(e.startTime) - startHour * 60) / span) * 100;
    const height = ((toMin(e.endTime) - toMin(e.startTime)) / span) * 100;
    const left = ((Number(e.dayOfWeek) - 1) / 7) * 100;
    body.append(h('button', {
      class: 'tt__block',
      type: 'button',
      style: `top:${top}%;height:${height}%;left:calc(${left}% + 2px);width:calc(${100 / 7}% - 5px)`,
      onclick: () => openCourseDetail(e.courseId, { role: 'STUDENT', selectedIds: new Set(list.map((x) => Number(x.courseId))) })
    },
      h('span', { class: 'code', text: e.code }),
      h('b', { text: e.name }),
      h('span', { text: `${fmt.time(e.startTime)}–${fmt.time(e.endTime)}` }),
      h('span', { text: e.location || '地点未定' })
    ));
  }

  return h('div', { class: 'timetable' },
    h('div', { class: 'tt__head' },
      h('span', { text: '时间' }),
      WEEK_ORDER.map((d) => h('span', { text: fmt.day(d) }))
    ),
    body
  );
}

function agenda(list) {
  const groups = WEEK_ORDER
    .map((d) => ({ day: d, items: list.filter((e) => Number(e.dayOfWeek) === d) }))
    .filter((g) => g.items.length);

  return h('div', { class: 'agenda' },
    groups.map((g) => h('section', { class: 'agenda__day' },
      h('h3', { text: fmt.day(g.day) }),
      g.items.map((e) => h('button', {
        class: 'agenda__item', type: 'button',
        onclick: () => openCourseDetail(e.courseId, { role: 'STUDENT', selectedIds: new Set(list.map((x) => Number(x.courseId))) })
      },
        h('span', { class: 'agenda__time', text: `${fmt.time(e.startTime)}–${fmt.time(e.endTime)}` }),
        h('span', null,
          h('b', { text: e.name }),
          h('span', { text: `${e.teacherName || '—'} · ${e.location || '地点未定'}` })
        )
      ))
    ))
  );
}

function note() {
  return h('p', { class: 'note' },
    '这里只列 ', h('b', { text: 'SELECTED' }),
    ' 的记录：接口按学生 id 过滤并按星期、上课时间排序。退课记录留在 enrollment 表里，但不占名额、也不出现在课表上。'
  );
}
