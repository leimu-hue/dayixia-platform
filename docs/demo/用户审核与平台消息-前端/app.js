'use strict';

/* ============================================================
   数据模型（本地内存模拟，无后端请求）
   ============================================================ */
const STATUS = { DISABLED: 0, NORMAL: 1, PENDING: 2, REJECTED: 3 };
const STATUS_META = {
  [STATUS.DISABLED]: { label: '禁用', cls: 'tag-disabled' },
  [STATUS.NORMAL]: { label: '正常', cls: 'tag-normal' },
  [STATUS.PENDING]: { label: '待审核', cls: 'tag-processing' },
  [STATUS.REJECTED]: { label: '已驳回', cls: 'tag-error' },
};
const ROLE_LABEL = { admin: '管理员', user: '普通用户' };
const DEMO_PASSWORD = 'dayixia123';
const MSG_PAGE_SIZE = 10;

let nextUserId = 20;
let nextMessageId = 500;

function pad2(n) { return String(n).padStart(2, '0'); }
function formatDateTime(d) {
  return `${d.getFullYear()}-${pad2(d.getMonth() + 1)}-${pad2(d.getDate())} ` +
    `${pad2(d.getHours())}:${pad2(d.getMinutes())}:${pad2(d.getSeconds())}`;
}
function nowString() { return formatDateTime(new Date()); }

const users = [
  { id: 1, username: 'admin01', email: 'admin01@example.com', nickname: '管理员小搭', role: 'admin', status: STATUS.NORMAL, rejectReason: '', lastLoginTime: '2026-12-27 09:12:30', createTime: '2026-11-20 09:00:00', password: DEMO_PASSWORD },
  { id: 11, username: 'admin02', email: 'admin02@example.com', nickname: '审核员二号', role: 'admin', status: STATUS.NORMAL, rejectReason: '', lastLoginTime: '2026-12-26 17:30:00', createTime: '2026-11-20 09:10:00', password: DEMO_PASSWORD },
  { id: 2, username: 'user01', email: 'user01@example.com', nickname: '小搭', role: 'user', status: STATUS.NORMAL, rejectReason: '', lastLoginTime: '2026-12-27 09:00:12', createTime: '2026-11-21 14:30:00', password: DEMO_PASSWORD },
  { id: 3, username: 'user02', email: 'user02@example.com', nickname: '阿码', role: 'user', status: STATUS.NORMAL, rejectReason: '', lastLoginTime: '2026-12-26 18:45:00', createTime: '2026-11-22 11:15:00', password: DEMO_PASSWORD },
  { id: 4, username: 'user03', email: 'user03@example.com', nickname: '小云', role: 'user', status: STATUS.DISABLED, rejectReason: '', lastLoginTime: '2026-11-28 08:12:00', createTime: '2026-11-23 16:40:00', password: DEMO_PASSWORD },
  { id: 5, username: 'dayixia', email: 'dayixia@example.com', nickname: '搭搭', role: 'user', status: STATUS.NORMAL, rejectReason: '', lastLoginTime: '2026-12-25 10:20:00', createTime: '2026-11-25 10:20:00', password: DEMO_PASSWORD },
  { id: 6, username: 'pending01', email: 'pending01@example.com', nickname: '', role: 'user', status: STATUS.PENDING, rejectReason: '', lastLoginTime: '—', createTime: '2026-12-27 10:05:10', password: DEMO_PASSWORD },
  { id: 7, username: 'pending02', email: 'pending02@example.com', nickname: '', role: 'user', status: STATUS.PENDING, rejectReason: '', lastLoginTime: '—', createTime: '2026-12-27 11:20:00', password: DEMO_PASSWORD },
  { id: 8, username: 'rejected01', email: 'rejected01@example.com', nickname: '', role: 'user', status: STATUS.REJECTED, rejectReason: '资料不完整，请补充真实邮箱与使用场景', lastLoginTime: '—', createTime: '2026-12-26 16:40:00', password: DEMO_PASSWORD },
  { id: 9, username: 'pending03', email: 'pending03@example.com', nickname: '', role: 'user', status: STATUS.PENDING, rejectReason: '', lastLoginTime: '—', createTime: '2026-12-27 15:20:00', password: DEMO_PASSWORD },
  { id: 10, username: 'empty01', email: 'empty01@example.com', nickname: '无消息用户', role: 'user', status: STATUS.NORMAL, rejectReason: '', lastLoginTime: '2026-12-27 08:30:00', createTime: '2026-12-25 12:00:00', password: DEMO_PASSWORD },
  { id: 12, username: 'disabled01', email: 'disabled01@example.com', nickname: '', role: 'user', status: STATUS.DISABLED, rejectReason: '', lastLoginTime: '2026-12-20 10:10:00', createTime: '2026-12-01 09:00:00', password: DEMO_PASSWORD },
  { id: 13, username: 'demo03', email: 'demo03@example.com', nickname: '演示三号', role: 'user', status: STATUS.NORMAL, rejectReason: '', lastLoginTime: '2026-12-24 16:00:00', createTime: '2026-12-02 11:20:00', password: DEMO_PASSWORD },
];

/** 收件箱：userId -> 消息数组 */
const inbox = new Map();

function addMessage(userId, data) {
  if (!inbox.has(userId)) inbox.set(userId, []);
  const message = {
    id: nextMessageId++,
    channel: 'PLATFORM',
    bizType: data.bizType,
    bizId: data.bizId,
    title: data.title,
    content: data.content,
    read: Boolean(data.read),
    createTime: data.createTime || nowString(),
  };
  inbox.get(userId).push(message);
  return message;
}

function pendingNotice(bizId, username, time, read) {
  return {
    bizType: 'USER_REVIEW_PENDING',
    bizId,
    title: '新用户待审核',
    content: `新用户 ${username} 等待审核`,
    read,
    createTime: time,
  };
}

// 管理员 admin01：共 14 条，前 3 条未读，用于演示分页「加载更多」
[
  pendingNotice(9, 'pending03', '2026-12-27 15:20:05', false),
  pendingNotice(7, 'pending02', '2026-12-27 11:20:03', false),
  pendingNotice(6, 'pending01', '2026-12-27 10:05:12', false),
  pendingNotice(8, 'rejected01', '2026-12-26 16:40:03', true),
  pendingNotice(10, 'empty01', '2026-12-25 12:00:02', true),
  pendingNotice(13, 'demo03', '2026-12-02 11:20:04', true),
  pendingNotice(12, 'disabled01', '2026-12-01 09:00:03', true),
  pendingNotice(5, 'dayixia', '2026-11-25 10:20:01', true),
  pendingNotice(4, 'user03', '2026-11-23 16:40:02', true),
  pendingNotice(3, 'user02', '2026-11-22 11:15:02', true),
  pendingNotice(2, 'user01', '2026-11-21 14:30:02', true),
  pendingNotice(97, 'historical_03', '2026-11-18 09:10:00', true),
  pendingNotice(98, 'historical_02', '2026-11-15 14:20:00', true),
  pendingNotice(99, 'historical_01', '2026-11-10 08:30:00', true),
].forEach((m) => addMessage(1, m));

// 管理员 admin02：与 admin01 同样收到待审核通知（用于验证审核后所有管理员提醒自动已读）
[
  pendingNotice(9, 'pending03', '2026-12-27 15:20:05', false),
  pendingNotice(7, 'pending02', '2026-12-27 11:20:03', false),
  pendingNotice(6, 'pending01', '2026-12-27 10:05:12', false),
  pendingNotice(8, 'rejected01', '2026-12-26 16:40:03', true),
].forEach((m) => addMessage(11, m));

// 普通用户：审核通过通知
function approvedNotice(userId, time, read) {
  return {
    bizType: 'USER_APPROVED',
    bizId: userId,
    title: '账号审核已通过',
    content: '您的账号已审核通过，可以正常登录使用。',
    read,
    createTime: time,
  };
}
addMessage(2, approvedNotice(2, '2026-12-27 09:00:05', false));
addMessage(3, approvedNotice(3, '2026-11-22 11:15:12', true));
addMessage(4, approvedNotice(4, '2026-11-28 08:12:10', true));
addMessage(5, approvedNotice(5, '2026-12-25 10:20:08', true));
addMessage(12, approvedNotice(12, '2026-12-20 10:10:06', true));
addMessage(13, approvedNotice(13, '2026-12-02 11:20:06', true));
// empty01 无消息，用于演示空状态

/* ============================================================
   工具函数
   ============================================================ */
const $ = (sel) => document.querySelector(sel);
const $$ = (sel) => Array.from(document.querySelectorAll(sel));
const srLive = $('#sr-live');

function escapeHtml(value) {
  return String(value ?? '')
    .replaceAll('&', '&amp;').replaceAll('<', '&lt;').replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;').replaceAll("'", '&#39;');
}
function icon(id, cls = 'icon') {
  return `<svg class="${cls}" aria-hidden="true"><use href="#${id}"/></svg>`;
}
function announce(text) {
  srLive.textContent = '';
  setTimeout(() => { srLive.textContent = text; }, 50);
}
function toast(message, type = 'ok') {
  const region = $('#toast-region');
  const el = document.createElement('div');
  el.className = 'toast' + (type === 'err' ? ' err' : '');
  el.innerHTML = `${icon(type === 'err' ? 'i-warn' : 'i-check-circle', 'icon t-icon')}` +
    `<span class="toast-text">${escapeHtml(message)}</span>` +
    `<button type="button" class="toast-close" aria-label="关闭通知">×</button>`;
  el.querySelector('.toast-close').addEventListener('click', () => el.remove());
  while (region.children.length >= 3) region.firstElementChild.remove();
  region.append(el);
  announce(message);
  setTimeout(() => el.remove(), 4200);
}
function getUser(id) { return users.find((u) => u.id === id) || null; }
function currentUser() { return getUser(state.sessionUserId); }
function isAdminUser(u) { return Boolean(u && u.role === 'admin'); }
function sortedMessages(userId) {
  const list = inbox.get(userId) || [];
  return list.slice().sort((a, b) => {
    if (a.createTime !== b.createTime) return a.createTime < b.createTime ? 1 : -1;
    return b.id - a.id;
  });
}
function unreadCount(userId) {
  return (inbox.get(userId) || []).filter((m) => !m.read).length;
}
function unreadBadgeText(n) { return n > 99 ? '99+' : String(n); }

/* ============================================================
   全局状态
   ============================================================ */
const state = {
  sessionUserId: null,
  route: 'login', // login | register | home | admin-users | forbidden
  authMode: 'login',
  loginBusy: false,
  registerBusy: false,
  loginErrors: {},
  registerErrors: {},
  loginAlert: null, // { type:'error'|'success', text, code? }
  admin: { id: '', keyword: '', status: '', page: 1, pageSize: 10 },
  rowBusyId: null,
  highlightUserId: null,
  confirm: { open: false, action: null, userId: null, loading: false },
  reject: { open: false, userId: null, loading: false },
  drawer: {
    open: false, loading: false, error: false, page: 1, items: [],
    loadingMore: false, loadedAll: false, markingAll: false, busies: new Set(),
  },
  demoFailNextList: false,
  demoConflictNext: false,
};

/* ============================================================
   Hash 路由（地址栏同步）
   ============================================================ */
let ignoreHashChange = false;

function applyHash(target) {
  try {
    history.replaceState(null, '', target);
  } catch {
    ignoreHashChange = true;
    location.hash = target;
  }
}
function parseHash() {
  const raw = location.hash.replace(/^#\/?/, '');
  const [path, query] = raw.split('?');
  return { path: path || '', params: new URLSearchParams(query || '') };
}
function syncHash() {
  if (!state.sessionUserId) {
    applyHash('#/' + (state.authMode === 'register' ? 'register' : 'login'));
    return;
  }
  if (state.route === 'admin-users' || state.route === 'forbidden') {
    const p = new URLSearchParams();
    if (state.route === 'admin-users') {
      if (state.admin.id) p.set('id', state.admin.id);
      if (state.admin.keyword) p.set('keyword', state.admin.keyword);
      if (state.admin.status !== '') p.set('status', state.admin.status);
      p.set('page', String(state.admin.page));
    }
    const qs = p.toString();
    applyHash('#/admin/users' + (qs ? '?' + qs : ''));
    return;
  }
  applyHash('#/home');
}

function parseAdminQuery(params) {
  const rawId = params.get('id') || '';
  const id = /^[1-9]\d*$/.test(rawId) ? rawId : '';
  const keyword = params.get('keyword') || '';
  const rawStatus = params.get('status');
  const status = rawStatus !== null && ['0', '1', '2', '3'].includes(rawStatus) ? rawStatus : '';
  const page = Math.max(1, parseInt(params.get('page') || '1', 10) || 1);
  state.admin.id = id;
  state.admin.keyword = keyword;
  state.admin.status = status;
  state.admin.page = page;
  state.highlightUserId = id ? Number(id) : null;
}

function navigate(route, options = {}) {
  if (route === 'home') {
    if (!state.sessionUserId) { showAuth('login'); return; }
    closeDrawer();
    state.route = 'home';
    state.highlightUserId = null;
    syncHash();
    renderAll();
    return;
  }
  if (route === 'admin-users') {
    if (!state.sessionUserId) { showAuth('login'); return; }
    if (options.setQuery) {
      state.admin.id = options.id ?? '';
      state.admin.keyword = options.keyword ?? '';
      state.admin.status = options.status ?? '';
      state.admin.page = options.page ?? 1;
    }
    state.highlightUserId = options.highlightUserId ?? null;
    if (!isAdminUser(currentUser())) {
      state.route = 'forbidden';
    } else {
      state.route = 'admin-users';
    }
    closeDrawer();
    syncHash();
    renderAll();
    return;
  }
}

/* ============================================================
   登录 / 注册视图
   ============================================================ */
function clearFormAlerts() {
  state.loginAlert = null;
  state.loginErrors = {};
  state.registerErrors = {};
  renderAuthState();
}

function showAuth(mode = 'login') {
  state.sessionUserId = null;
  closeDrawerImmediate();
  state.authMode = mode;
  state.route = mode;
  state.loginErrors = {};
  state.registerErrors = {};
  state.loginAlert = null;
  state.loginBusy = false;
  state.registerBusy = false;
  syncHash();
  renderAll();
}

function setAuthMode(mode) {
  state.authMode = mode;
  state.route = mode;
  state.loginErrors = {};
  state.registerErrors = {};
  state.loginAlert = null;
  syncHash();
  renderAll();
  if (mode === 'login') $('#login-account').focus();
  else $('#reg-username').focus();
}

function setLoginAlert(type, text, code) {
  state.loginAlert = { type, text, code };
  renderAuthState();
}

function setFieldError(kind, key, message) {
  const errors = kind === 'login' ? state.loginErrors : state.registerErrors;
  if (message) errors[key] = message; else delete errors[key];
  renderAuthState();
}

function renderAuthState() {
  // Tab 与面板
  const isLogin = state.authMode === 'login';
  const tabLogin = $('#tab-login');
  const tabRegister = $('#tab-register');
  tabLogin.setAttribute('aria-selected', String(isLogin));
  tabLogin.tabIndex = isLogin ? 0 : -1;
  tabRegister.setAttribute('aria-selected', String(!isLogin));
  tabRegister.tabIndex = isLogin ? -1 : 0;
  $('#panel-login').hidden = !isLogin;
  $('#panel-register').hidden = isLogin;

  // 登录提示条
  const slot = $('#login-alert-slot');
  if (state.loginAlert) {
    const a = state.loginAlert;
    slot.innerHTML = `<div class="alert alert-${a.type}" role="alert">` +
      icon(a.type === 'success' ? 'i-check-circle' : 'i-warn') +
      `<div class="alert-body">${escapeHtml(a.text)}</div>` +
      (a.code ? `<span class="alert-code">${escapeHtml(a.code)}</span>` : '') +
      `</div>`;
  } else {
    slot.innerHTML = '';
  }

  // 登录字段错误
  const fieldMap = [
    ['login', 'account', 'err-login-account', 'wrap-login-account'],
    ['login', 'password', 'err-login-password', 'wrap-login-password'],
    ['register', 'username', 'err-reg-username', 'wrap-reg-username'],
    ['register', 'email', 'err-reg-email', 'wrap-reg-email'],
    ['register', 'password', 'err-reg-password', 'wrap-reg-password'],
    ['register', 'confirm', 'err-reg-confirm', 'wrap-reg-confirm'],
  ];
  for (const [kind, key, errId, wrapId] of fieldMap) {
    const errors = kind === 'login' ? state.loginErrors : state.registerErrors;
    const errEl = document.getElementById(errId);
    const wrapEl = document.getElementById(wrapId);
    const msg = errors[key];
    errEl.classList.toggle('show', Boolean(msg));
    errEl.querySelector('span').textContent = msg || '';
    wrapEl.classList.toggle('has-error', Boolean(msg));
  }

  // 提交按钮忙碌态
  const btnLogin = $('#btn-login');
  btnLogin.disabled = state.loginBusy;
  btnLogin.innerHTML = state.loginBusy ? '<span class="spinner" aria-hidden="true"></span>登录中…' : '登录';
  const btnRegister = $('#btn-register');
  btnRegister.disabled = state.registerBusy;
  btnRegister.innerHTML = state.registerBusy ? '<span class="spinner" aria-hidden="true"></span>提交中…' : '注册';
}

function clearFieldErrorsOnInput() {
  $('#login-account').addEventListener('input', () => {
    if (state.loginErrors.account) setFieldError('login', 'account', '');
  });
  $('#login-password').addEventListener('input', () => {
    if (state.loginErrors.password) setFieldError('login', 'password', '');
    if (state.loginAlert && state.loginAlert.type === 'error') {
      state.loginAlert = null;
      renderAuthState();
    }
  });
  const regMap = [
    ['#reg-username', 'username'], ['#reg-email', 'email'],
    ['#reg-password', 'password'], ['#reg-confirm', 'confirm'],
  ];
  for (const [sel, key] of regMap) {
    $(sel).addEventListener('input', () => {
      if (state.registerErrors[key]) setFieldError('register', key, '');
    });
  }
}

function fillDemoAccount(username) {
  $('#login-account').value = username;
  $('#login-password').value = DEMO_PASSWORD;
  state.loginErrors = {};
  state.loginAlert = null;
  renderAuthState();
  $('#btn-login').focus();
}

function handleLoginSubmit(event) {
  event.preventDefault();
  if (state.loginBusy) return;
  const account = $('#login-account').value.trim();
  const password = $('#login-password').value;
  const errors = {};
  if (!account) errors.account = '请输入用户名或邮箱';
  if (!password) errors.password = '请输入密码';
  state.loginErrors = errors;
  state.loginAlert = null;
  if (Object.keys(errors).length > 0) {
    renderAuthState();
    return;
  }
  state.loginBusy = true;
  renderAuthState();
  setTimeout(() => {
    state.loginBusy = false;
    const lowered = account.toLowerCase();
    const user = users.find((u) =>
      u.username.toLowerCase() === lowered || u.email.toLowerCase() === lowered);
    if (!user || user.password !== password) {
      setLoginAlert('error', '账号或密码错误', '40103');
      return;
    }
    if (user.status === STATUS.DISABLED) {
      setLoginAlert('error', '账号已被禁用', '40104');
      return;
    }
    if (user.status === STATUS.PENDING) {
      setLoginAlert('error', '账号待审核', '40107');
      return;
    }
    if (user.status === STATUS.REJECTED) {
      setLoginAlert('error', `账号审核未通过：${user.rejectReason || '未填写原因'}`, '40108');
      return;
    }
    // 登录成功：正常账号
    user.lastLoginTime = nowString();
    state.sessionUserId = user.id;
    state.authMode = 'login';
    state.loginAlert = null;
    state.loginErrors = {};
    state.route = 'home';
    resetDrawerState();
    syncHash();
    renderAll();
    toast(`登录成功，欢迎回来 ${user.nickname || user.username}`);
  }, 280);
}

function validateRegisterForm(values) {
  const errors = {};
  if (!/^[A-Za-z0-9_]{3,32}$/.test(values.username)) {
    errors.username = '用户名为 3–32 位字母、数字或下划线';
  }
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(values.email) || values.email.length > 128) {
    errors.email = '请输入有效的邮箱地址';
  }
  if (!/^(?=.*[A-Za-z])(?=.*\d).{8,64}$/.test(values.password)) {
    errors.password = '密码需 8–64 位且同时包含字母与数字';
  }
  if (values.confirm !== values.password || !values.confirm) {
    errors.confirm = '两次输入的密码不一致';
  }
  return errors;
}

function handleRegisterSubmit(event) {
  event.preventDefault();
  if (state.registerBusy) return;
  const values = {
    username: $('#reg-username').value.trim(),
    email: $('#reg-email').value.trim(),
    password: $('#reg-password').value,
    confirm: $('#reg-confirm').value,
  };
  const errors = validateRegisterForm(values);
  state.registerErrors = errors;
  state.loginAlert = null;
  if (Object.keys(errors).length > 0) {
    renderAuthState();
    return;
  }
  state.registerBusy = true;
  renderAuthState();
  setTimeout(() => {
    state.registerBusy = false;
    const usernameTaken = users.some((u) => u.username.toLowerCase() === values.username.toLowerCase());
    if (usernameTaken) {
      state.registerErrors = { username: '用户名已存在，请更换用户名' };
      renderAuthState();
      return;
    }
    const emailTaken = users.some((u) => u.email.toLowerCase() === values.email.toLowerCase());
    if (emailTaken) {
      state.registerErrors = { email: '邮箱已存在，请更换邮箱' };
      renderAuthState();
      return;
    }
    const createTime = nowString();
    const newUser = {
      id: nextUserId++,
      username: values.username,
      email: values.email,
      nickname: '',
      role: 'user',
      status: STATUS.PENDING,
      rejectReason: '',
      lastLoginTime: '—',
      createTime,
      password: values.password,
    };
    users.push(newUser);
    // 通知全部正常状态管理员
    const admins = users.filter((u) => u.role === 'admin' && u.status === STATUS.NORMAL);
    for (const admin of admins) {
      addMessage(admin.id, pendingNotice(newUser.id, newUser.username, createTime, false));
    }
    // 清空注册表单，切回登录表单并提示
    $('#form-register').reset();
    $('#form-login').reset();
    state.registerErrors = {};
    state.loginErrors = {};
    state.authMode = 'login';
    state.route = 'login';
    state.loginAlert = {
      type: 'success',
      text: '注册成功，请等待管理员审核后登录',
    };
    syncHash();
    renderAll();
    toast('注册成功，请等待管理员审核后登录');
    $('#login-account').focus();
  }, 320);
}

/* ============================================================
   总渲染入口
   ============================================================ */
function renderAll() {
  const user = currentUser();
  const loggedIn = Boolean(state.sessionUserId && user);
  if (!loggedIn) {
    $('#view-app').hidden = true;
    $('#view-auth').hidden = false;
    renderAuthState();
    return;
  }
  $('#view-auth').hidden = true;
  $('#view-app').hidden = false;
  renderShell();
  renderCurrentPage();
  renderDrawer();
}

function updateBellBadge() {
  const user = currentUser();
  const n = user ? unreadCount(user.id) : 0;
  const badge = $('#bell-badge');
  badge.hidden = n === 0;
  badge.textContent = unreadBadgeText(n);
  const bell = $('#btn-bell');
  bell.setAttribute('aria-expanded', String(state.drawer.open));
  bell.setAttribute('aria-label', n > 0 ? `平台消息，${n} 条未读` : '平台消息');
}

function renderShell() {
  const user = currentUser();
  // 身份信息：与正式外壳一致，展示昵称（无昵称时用用户名），底部区由 placeFooterControls 摆到侧栏左下角或窄屏顶栏
  const displayName = user.nickname || user.username;
  $('#chip-name').textContent = displayName;
  $('#chip-avatar').textContent = (displayName || '?').charAt(0).toUpperCase();
  $('#account-meta-name').textContent = displayName;
  $('#account-meta-sub').textContent = `@${user.username} · ${ROLE_LABEL[user.role]}`;
  $('#user-chip').setAttribute('aria-label', `账号菜单：${displayName}`);
  $('#user-menu-pop').hidden = true;
  $('#user-chip').setAttribute('aria-expanded', 'false');
  // 角色切换下拉：保证当前登录账号一定有选项
  const sel = $('#role-switch');
  for (const opt of Array.from(sel.querySelectorAll('option[data-dynamic]'))) opt.remove();
  if (!['1', '2'].includes(String(user.id))) {
    const opt = document.createElement('option');
    opt.value = String(user.id);
    opt.dataset.dynamic = 'true';
    opt.textContent = `${user.nickname || user.username}（${ROLE_LABEL[user.role]}）`;
    sel.append(opt);
  }
  sel.value = String(user.id);
  // 侧边导航
  const admin = isAdminUser(user);
  $('#nav-admin').hidden = !admin;
  $('#nav-admin-title').hidden = !admin;
  for (const link of $$('.nav-link')) {
    const active = link.dataset.route === state.route;
    if (active) link.setAttribute('aria-current', 'page');
    else link.removeAttribute('aria-current');
  }
  updateBellBadge();
}

let lastRenderedRoute = null;

function renderCurrentPage() {
  const user = currentUser();
  if (isAdminUser(user) && state.route === 'forbidden') state.route = 'home';
  if (lastRenderedRoute !== state.route) {
    lastRenderedRoute = state.route;
    window.scrollTo(0, 0);
  }
  const pages = { home: $('#page-home'), 'admin-users': $('#page-admin'), forbidden: $('#page-forbidden') };
  for (const [name, el] of Object.entries(pages)) el.hidden = state.route !== name;
  if (state.route === 'home') renderHome();
  else if (state.route === 'admin-users') {
    if (!isAdminUser(user)) {
      state.route = 'forbidden';
      renderCurrentPage();
      return;
    }
    renderAdminPage();
  }
}

/* ============================================================
   首页
   ============================================================ */
function renderHome() {
  const user = currentUser();
  const unread = unreadCount(user.id);
  const hero = $('#home-hero');

  if (isAdminUser(user)) {
    const pending = users.filter((u) => u.status === STATUS.PENDING).length;
    hero.innerHTML = `
      <div class="home-hero-text">
        <h2>你好，${escapeHtml(user.nickname || user.username)}</h2>
        <p>当前有 <strong>${pending}</strong> 个新注册账号等待审核${unread > 0 ? `，你有 <strong>${unread}</strong> 条未读平台消息` : '，暂无未读平台消息'}。</p>
        <div class="home-hero-actions">
          <button type="button" class="btn btn-primary" data-home-action="pending">去审核待审核账号</button>
          ${unread > 0 ? '<button type="button" class="btn" data-home-action="drawer">查看未读消息</button>' : ''}
        </div>
      </div>`;
  } else {
    hero.innerHTML = `
      <div class="home-hero-text">
        <h2>你好，${escapeHtml(user.nickname || user.username)}</h2>
        <p>${unread > 0 ? `你有 <strong>${unread}</strong> 条未读平台消息，审核结果会通过左下角消息铃铛通知你。` : '暂无未读平台消息，审核结果等平台通知会通过左下角消息铃铛送达。'}</p>
        <div class="home-hero-actions">
          <button type="button" class="btn btn-primary" data-home-action="drawer">${unread > 0 ? '查看消息' : '打开消息抽屉'}</button>
        </div>
      </div>`;
  }

  for (const btn of hero.querySelectorAll('[data-home-action]')) {
    btn.addEventListener('click', () => {
      if (btn.dataset.homeAction === 'pending') {
        navigate('admin-users', { setQuery: true, status: '2', keyword: '', page: 1 });
      } else {
        openDrawer();
      }
    });
  }

  const conflictBtn = $('#btn-demo-conflict');
  conflictBtn.textContent = state.demoConflictNext
    ? '已开启：下一次审核操作返回 42247（点击取消）'
    : '模拟审核状态冲突（42247）';
}

/* ============================================================
   管理端用户管理
   ============================================================ */
function adminFilteredUsers() {
  const kw = state.admin.keyword.trim().toLowerCase();
  let list = users.slice();
  if (state.admin.id) {
    list = list.filter((u) => String(u.id) === state.admin.id);
  }
  if (kw) {
    list = list.filter((u) =>
      u.username.toLowerCase().startsWith(kw) || u.email.toLowerCase().startsWith(kw));
  }
  if (state.admin.status !== '') {
    list = list.filter((u) => u.status === Number(state.admin.status));
  }
  list.sort((a, b) => {
    if (a.createTime !== b.createTime) return a.createTime < b.createTime ? 1 : -1;
    return b.id - a.id;
  });
  return list;
}

function renderAdminPage() {
  const me = currentUser();
  $('#flt-keyword').value = state.admin.keyword;
  $('#flt-status').value = state.admin.status;

  const list = adminFilteredUsers();
  const size = state.admin.pageSize;
  const total = list.length;
  const pageCount = Math.max(1, Math.ceil(total / size));
  if (state.admin.page > pageCount) {
    state.admin.page = pageCount;
    syncHash();
  }
  const page = state.admin.page;
  const pageItems = list.slice((page - 1) * size, page * size);

  renderAdminFilterTags();

  // 表格行
  const tbody = $('#user-tbody');
  if (pageItems.length === 0) {
    tbody.innerHTML = '';
    $('.table-wrapper table').hidden = true;
    $('#table-empty').hidden = false;
  } else {
    $('.table-wrapper table').hidden = false;
    $('#table-empty').hidden = true;
    tbody.innerHTML = pageItems.map((u) => {
      const meta = STATUS_META[u.status];
      const isMe = u.id === me.id;
      const busy = state.rowBusyId === u.id;
      const reason = u.status === STATUS.REJECTED && u.rejectReason
        ? `<span class="reason-cell" title="${escapeHtml(u.rejectReason)}">${escapeHtml(u.rejectReason)}</span>`
        : '<span class="reason-empty">—</span>';
      const highlight = state.highlightUserId === u.id;
      return `<tr data-user-id="${u.id}"${highlight ? ' class="row-highlight"' : ''}>
        <td>
          <span class="cell-user">
            <span class="avatar" aria-hidden="true">${escapeHtml((u.nickname || u.username)[0].toUpperCase())}</span>
            <span class="u-main">
              <span class="u-name">${escapeHtml(u.username)}${isMe ? ' <span class="tag tag-me">当前账号</span>' : ''}</span>
              <span class="u-nick">${escapeHtml(u.nickname || '—')}</span>
            </span>
          </span>
        </td>
        <td class="cell-email">${escapeHtml(u.email)}</td>
        <td>${u.role === 'admin' ? '<span class="tag tag-role">管理员</span>' : '<span class="tag tag-me">普通用户</span>'}</td>
        <td><span class="tag ${meta.cls}"><span class="dot"></span>${meta.label}</span></td>
        <td>${reason}</td>
        <td class="time">${escapeHtml(u.lastLoginTime || '—')}</td>
        <td class="time">${escapeHtml(u.createTime)}</td>
        <td>${renderAdminOps(u, isMe, busy)}</td>
      </tr>`;
    }).join('');
  }

  // 操作按钮
  for (const btn of tbody.querySelectorAll('[data-action]')) {
    btn.addEventListener('click', () => {
      const user = getUser(Number(btn.dataset.id));
      if (!user || state.rowBusyId !== null) return;
      const action = btn.dataset.action;
      if (action === 'reject') openRejectDialog(user.id);
      else openConfirm(action, user.id);
    });
  }

  renderAdminPagination(total, page, pageCount);
  scrollHighlightIntoView();
}

function scrollHighlightIntoView() {
  if (!state.highlightUserId) return;
  const row = $(`#user-tbody tr[data-user-id="${state.highlightUserId}"]`);
  if (!row) return;
  const reduce = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  row.scrollIntoView({ block: 'nearest', behavior: reduce ? 'auto' : 'smooth' });
}

function renderAdminOps(u, isMe, busy) {
  if (isMe) return '<span class="ops"><span class="muted">—</span></span>';
  const dis = busy ? ' disabled' : '';
  const id = `data-id="${u.id}"`;
  if (u.status === STATUS.NORMAL) {
    return `<span class="ops"><button type="button" class="btn-link danger" data-action="disable" ${id}${dis}>禁用</button></span>`;
  }
  if (u.status === STATUS.DISABLED) {
    return `<span class="ops"><button type="button" class="btn-link" data-action="enable" ${id}${dis}>启用</button></span>`;
  }
  if (u.status === STATUS.PENDING) {
    return `<span class="ops">
      <button type="button" class="btn-link success" data-action="approve" ${id}${dis}>通过</button>
      <button type="button" class="btn-link danger" data-action="reject" ${id}${dis}>驳回</button>
    </span>`;
  }
  if (u.status === STATUS.REJECTED) {
    return `<span class="ops"><button type="button" class="btn-link success" data-action="approve" ${id}${dis}>通过</button></span>`;
  }
  return '<span class="ops"><span class="muted">—</span></span>';
}

function renderAdminFilterTags() {
  const box = $('#filter-tags');
  const chips = [];
  if (state.admin.id) {
    chips.push(`<span class="chip">用户 ID：${escapeHtml(state.admin.id)}<button type="button" data-remove="id" aria-label="移除用户 ID 筛选">×</button></span>`);
  }
  if (state.admin.keyword) {
    chips.push(`<span class="chip">关键字：${escapeHtml(state.admin.keyword)}<button type="button" data-remove="keyword" aria-label="移除关键字筛选">×</button></span>`);
  }
  if (state.admin.status !== '') {
    const label = STATUS_META[Number(state.admin.status)].label;
    chips.push(`<span class="chip">状态：${label}<button type="button" data-remove="status" aria-label="移除状态筛选">×</button></span>`);
  }
  if (chips.length === 0) {
    box.hidden = true;
    box.innerHTML = '';
    return;
  }
  box.hidden = false;
  box.innerHTML = `<span>已选条件：</span>${chips.join('')}<button type="button" class="btn-link" data-remove="all">清空筛选</button>`;
  for (const btn of box.querySelectorAll('[data-remove]')) {
    btn.addEventListener('click', () => {
      const key = btn.dataset.remove;
      if (key === 'id' || key === 'all') state.admin.id = '';
      if (key === 'keyword' || key === 'all') state.admin.keyword = '';
      if (key === 'status' || key === 'all') state.admin.status = '';
      state.admin.page = 1;
      state.highlightUserId = null;
      syncHash();
      renderAll();
      window.scrollTo(0, 0);
    });
  }
}

function renderAdminPagination(total, page, pageCount) {
  const box = $('#pagination');
  const pages = [];
  for (let p = 1; p <= pageCount; p += 1) {
    if (pageCount <= 7 || p === 1 || p === pageCount || Math.abs(p - page) <= 1) pages.push(p);
    else if (pages[pages.length - 1] !== '…') pages.push('…');
  }
  box.innerHTML = `<span class="total">共 ${total} 条</span>
    <button type="button" class="pager" data-page="${page - 1}" ${page <= 1 ? 'disabled' : ''} aria-label="上一页">‹</button>
    ${pages.map((p) => p === '…'
      ? '<span aria-hidden="true">…</span>'
      : `<button type="button" class="pager" data-page="${p}" ${p === page ? 'aria-current="page"' : ''}>${p}</button>`).join('')}
    <button type="button" class="pager" data-page="${page + 1}" ${page >= pageCount ? 'disabled' : ''} aria-label="下一页">›</button>`;
  for (const btn of box.querySelectorAll('button[data-page]')) {
    btn.addEventListener('click', () => {
      const p = Number(btn.dataset.page);
      if (p < 1 || p > pageCount || p === state.admin.page) return;
      state.admin.page = p;
      state.highlightUserId = null;
      syncHash();
      renderAll();
      window.scrollTo(0, 0);
    });
  }
}

/* ============================================================
   消息铃铛与抽屉
   ============================================================ */
let drawerLoadSeq = 0;

function resetDrawerState() {
  drawerLoadSeq += 1;
  state.drawer = {
    open: false, loading: false, error: false, page: 1, items: [],
    loadingMore: false, loadedAll: false, markingAll: false, busies: new Set(),
  };
}

function closeDrawerImmediate() {
  resetDrawerState();
  document.body.style.overflow = '';
  const mask = $('#drawer-mask');
  const drawer = $('#msg-drawer');
  if (mask) mask.classList.remove('open');
  if (drawer) {
    drawer.classList.remove('open');
    drawer.setAttribute('aria-hidden', 'true');
  }
  const bell = $('#btn-bell');
  if (bell) bell.setAttribute('aria-expanded', 'false');
}

function openDrawer() {
  const user = currentUser();
  if (!user) return;
  if (state.drawer.open) {
    // 已打开时收起（铃铛切换行为）
    closeDrawer();
    return;
  }
  state.drawer.open = true;
  state.drawer.loading = true;
  state.drawer.error = false;
  state.drawer.page = 1;
  state.drawer.items = [];
  state.drawer.loadingMore = false;
  state.drawer.loadedAll = false;
  state.drawer.markingAll = false;
  state.drawer.busies = new Set();
  const seq = ++drawerLoadSeq;
  renderDrawer();
  $('#btn-drawer-close').focus();

  setTimeout(() => {
    if (!state.drawer.open || seq !== drawerLoadSeq) return;
    if (state.demoFailNextList) {
      state.demoFailNextList = false;
      state.drawer.loading = false;
      state.drawer.error = true;
      renderDrawer();
      return;
    }
    loadDrawerPage(1, seq);
  }, 260);
}

function loadDrawerPage(page, seq) {
  const user = currentUser();
  if (!user) return;
  const all = sortedMessages(user.id);
  state.drawer.page = page;
  state.drawer.items = all.slice(0, page * MSG_PAGE_SIZE);
  state.drawer.loadedAll = state.drawer.items.length >= all.length;
  state.drawer.loading = false;
  state.drawer.error = false;
  renderDrawer();
}

function closeDrawer() {
  if (!state.drawer.open) return;
  drawerLoadSeq += 1;
  state.drawer.open = false;
  state.drawer.loading = false;
  state.drawer.loadingMore = false;
  state.drawer.markingAll = false;
  renderDrawer();
  const bell = $('#btn-bell');
  if (bell && !$('#view-app').hidden) bell.focus();
}

function messageItemHtml(m) {
  const unread = !m.read;
  const isPending = m.bizType === 'USER_REVIEW_PENDING';
  return `<li class="msg-item${unread ? ' unread' : ''}" data-msg-id="${m.id}">
    ${unread ? '<span class="unread-dot" aria-hidden="true"></span>' : ''}
    <div class="msg-top">
      <span class="msg-title">${escapeHtml(m.title)}</span>
      ${unread ? '<span class="tag tag-processing msg-tag">未读</span>' : ''}
    </div>
    <p class="msg-content">${escapeHtml(m.content)}</p>
    <div class="msg-foot">
      <span class="msg-time">${escapeHtml(m.createTime)}</span>
      ${isPending ? `<button type="button" class="btn-link msg-action" data-msg-action="go-review">去审核</button>` : ''}
    </div>
  </li>`;
}

function renderDrawer() {
  updateBellBadge();
  document.body.style.overflow = state.drawer.open ? 'hidden' : '';
  const mask = $('#drawer-mask');
  const drawer = $('#msg-drawer');
  mask.classList.toggle('open', state.drawer.open);
  drawer.classList.toggle('open', state.drawer.open);
  drawer.setAttribute('aria-hidden', String(!state.drawer.open));
  if (!state.drawer.open) {
    $('#drawer-foot').hidden = true;
    return;
  }

  const user = currentUser();
  const n = user ? unreadCount(user.id) : 0;
  $('#drawer-unread-note').textContent = n > 0 ? `未读 ${n} 条` : '';
  const readAllBtn = $('#btn-read-all');
  readAllBtn.disabled = n === 0 || state.drawer.markingAll || state.drawer.loading;
  readAllBtn.innerHTML = state.drawer.markingAll
    ? '<span class="spinner" aria-hidden="true"></span>全部已读'
    : '全部已读';

  const body = $('#drawer-body');
  const foot = $('#drawer-foot');

  if (state.drawer.loading) {
    foot.hidden = true;
    body.innerHTML = Array.from({ length: 3 }).map(() => `
      <div class="skeleton-row" aria-hidden="true">
        <div class="skeleton w-40"></div>
        <div class="skeleton w-90"></div>
        <div class="skeleton w-60"></div>
      </div>`).join('');
    return;
  }

  if (state.drawer.error) {
    foot.hidden = true;
    body.innerHTML = `<div class="drawer-error" role="alert">
      ${icon('i-warn')}
      <div>
        <p>消息加载失败，请检查网络或稍后重试。</p>
        <button type="button" class="btn btn-sm" id="btn-drawer-retry">重试</button>
      </div>
    </div>`;
    const retry = $('#btn-drawer-retry');
    if (retry) {
      retry.addEventListener('click', () => {
        state.drawer.loading = true;
        state.drawer.error = false;
        const seq = ++drawerLoadSeq;
        renderDrawer();
        setTimeout(() => {
          if (!state.drawer.open || seq !== drawerLoadSeq) return;
          loadDrawerPage(1, seq);
        }, 260);
      });
    }
    return;
  }

  if (state.drawer.items.length === 0) {
    foot.hidden = true;
    body.innerHTML = `<div class="drawer-state">
      ${icon('i-inbox')}
      <p>暂无消息</p>
      <p class="hint">审核提醒与审核结果会在这里通知你</p>
    </div>`;
    return;
  }

  body.innerHTML = `<ul class="msg-list">${state.drawer.items.map(messageItemHtml).join('')}</ul>`;

  // 单条已读 / 去审核
  for (const item of body.querySelectorAll('.msg-item')) {
    item.addEventListener('click', (event) => {
      const id = Number(item.dataset.msgId);
      const goReview = event.target.closest('[data-msg-action="go-review"]');
      if (goReview) {
        event.stopPropagation();
        markMessageRead(id);
        closeDrawer();
        jumpToReviewTarget(id);
        return;
      }
      markMessageRead(id);
    });
  }

  // 底部加载更多 / 无更多提示
  if (state.drawer.loadedAll) {
    foot.hidden = false;
    foot.innerHTML = '没有更多了';
  } else {
    foot.hidden = false;
    foot.innerHTML = state.drawer.loadingMore
      ? `<button type="button" class="btn btn-sm" disabled><span class="spinner" aria-hidden="true"></span>加载中…</button>`
      : `<button type="button" class="btn btn-sm" id="btn-load-more">加载更多</button>`;
    const more = $('#btn-load-more');
    if (more) {
      more.addEventListener('click', () => {
        if (state.drawer.loadingMore) return;
        state.drawer.loadingMore = true;
        const seq = ++drawerLoadSeq;
        renderDrawer();
        setTimeout(() => {
          if (!state.drawer.open || seq !== drawerLoadSeq) return;
          state.drawer.loadingMore = false;
          loadDrawerPage(state.drawer.page + 1, seq);
        }, 320);
      });
    }
  }
}

function jumpToReviewTarget(msgId) {
  const me = currentUser();
  const msg = (inbox.get(me?.id) || []).find((m) => m.id === msgId);
  if (!msg) {
    navigate('admin-users', { setQuery: true, id: '', keyword: '', status: '', page: 1 });
    return;
  }
  // 接口按用户 ID 精确筛选：不解析消息正文文案；目标已被处理时仍展示其当前状态
  navigate('admin-users', {
    setQuery: true,
    id: String(msg.bizId),
    keyword: '',
    status: '',
    page: 1,
    highlightUserId: msg.bizId,
  });
}

function markMessageRead(id) {
  const user = currentUser();
  if (!user) return;
  const msg = (inbox.get(user.id) || []).find((m) => m.id === id);
  if (!msg || msg.read) return; // 已读条目点击无额外请求
  msg.read = true;
  announce('消息已标记为已读');
  renderDrawer();
}

function markAllMessagesRead() {
  const user = currentUser();
  if (!user) return;
  const n = unreadCount(user.id);
  if (n === 0 || state.drawer.markingAll) return;
  state.drawer.markingAll = true;
  const seq = drawerLoadSeq;
  renderDrawer();
  setTimeout(() => {
    if (!state.drawer.open || seq !== drawerLoadSeq) return;
    for (const m of inbox.get(user.id) || []) m.read = true;
    state.drawer.markingAll = false;
    renderDrawer();
    toast('已将全部消息标记为已读');
    announce('已将全部消息标记为已读');
  }, 300);
}

/* ============================================================
   审核 / 状态操作与弹窗
   ============================================================ */
function markPendingReadForBiz(bizId) {
  for (const list of inbox.values()) {
    for (const m of list) {
      if (m.channel === 'PLATFORM' && m.bizType === 'USER_REVIEW_PENDING'
        && m.bizId === bizId && !m.read) {
        m.read = true;
      }
    }
  }
}

function openConfirm(action, userId) {
  const user = getUser(userId);
  if (!user) return;
  state.confirm = { open: true, action, userId, loading: false };
  renderDialogs();
  const dlg = $('#dlg-confirm');
  if (!dlg.open) dlg.showModal();
}

function closeConfirm() {
  if (state.confirm.loading) return;
  state.confirm = { open: false, action: null, userId: null, loading: false };
  const dlg = $('#dlg-confirm');
  if (dlg.open) dlg.close();
}

function renderDialogs() {
  renderConfirmDialog();
  renderRejectDialog();
}

function renderConfirmDialog() {
  const c = state.confirm;
  if (!c.action) return;
  const user = getUser(c.userId);
  if (!user) return;
  let title = '确认操作';
  let text = '';
  let okText = '确定';
  let okClass = 'btn btn-primary';
  let iconId = 'i-info';
  let iconClass = 'dlg-icon info';
  if (c.action === 'disable') {
    title = '确认禁用该账号？';
    text = `禁用后，「${user.username}」已签发的访问令牌与刷新令牌将立即失效，无法继续访问平台。`;
    okText = '确认禁用';
    okClass = 'btn btn-danger-solid';
    iconId = 'i-warn';
    iconClass = 'dlg-icon danger';
  } else if (c.action === 'enable') {
    title = '确认启用该账号？';
    text = `启用后，「${user.username}」可重新登录使用平台。`;
    okText = '确认启用';
    iconId = 'i-info';
    iconClass = 'dlg-icon info';
  } else if (c.action === 'approve') {
    const isRejudge = user.status === STATUS.REJECTED;
    title = isRejudge ? '确认改判通过？' : '确认通过该账号？';
    text = isRejudge
      ? `改判通过后，「${user.username}」此前的驳回原因将被清空，并收到「账号审核已通过」平台消息，可正常登录。`
      : `通过后，「${user.username}」将收到「账号审核已通过」平台消息并可立即登录；管理员待审核提醒将自动标记为已读。`;
    okText = '确认通过';
    iconId = 'i-check-circle';
    iconClass = 'dlg-icon info';
  }
  $('#confirm-title').textContent = title;
  $('#confirm-text').textContent = text;
  const iconEl = $('#confirm-icon');
  iconEl.className = iconClass;
  iconEl.innerHTML = icon(iconId);
  const ok = $('#btn-confirm-ok');
  ok.className = okClass;
  ok.disabled = c.loading;
  ok.innerHTML = c.loading ? '<span class="spinner" aria-hidden="true"></span>处理中…' : okText;
  $('#btn-confirm-cancel').disabled = c.loading;
}

function submitConfirm() {
  const c = state.confirm;
  if (!c.action || c.loading) return;
  const user = getUser(c.userId);
  if (!user) { closeConfirm(); return; }
  c.loading = true;
  renderConfirmDialog();
  const action = c.action;
  const userId = c.userId;
  setTimeout(() => {
    const target = getUser(userId);
    const failInvalid = () => {
      state.confirm.loading = false;
      $('#dlg-confirm').close();
      state.confirm = { open: false, action: null, userId: null, loading: false };
      toast('当前账号状态不允许该操作（42247）', 'err');
      renderAll();
    };
    if (!target) { failInvalid(); return; }
    if (action === 'approve') {
      if (state.demoConflictNext) {
        state.demoConflictNext = false;
        failInvalid();
        renderAll();
        return;
      }
      if (target.status !== STATUS.PENDING && target.status !== STATUS.REJECTED) {
        failInvalid();
        return;
      }
      target.status = STATUS.NORMAL;
      target.rejectReason = '';
      addMessage(target.id, approvedNotice(target.id, nowString(), false));
      markPendingReadForBiz(target.id);
      toast('审核已通过');
      announce(`已通过账号 ${target.username} 的审核`);
    } else if (action === 'disable') {
      if (target.status !== STATUS.NORMAL) { failInvalid(); return; }
      target.status = STATUS.DISABLED;
      toast(`已禁用账号 ${target.username}`);
    } else if (action === 'enable') {
      if (target.status !== STATUS.DISABLED) { failInvalid(); return; }
      target.status = STATUS.NORMAL;
      toast(`已启用账号 ${target.username}`);
    }
    state.confirm = { open: false, action: null, userId: null, loading: false };
    state.highlightUserId = null;
    const dlg = $('#dlg-confirm');
    if (dlg.open) dlg.close();
    renderAll();
  }, 320);
}

function openRejectDialog(userId) {
  const user = getUser(userId);
  if (!user) return;
  state.reject = { open: true, userId, loading: false, error: '' };
  const textarea = $('#reject-reason');
  textarea.value = '';
  $('#wrap-reject-reason').classList.remove('has-error');
  $('#reject-error').classList.remove('show');
  $('#reject-counter').textContent = '0 / 200';
  $('#reject-target').textContent = `${user.username}（${user.email}）`;
  renderRejectDialog();
  const dlg = $('#dlg-reject');
  if (!dlg.open) dlg.showModal();
  textarea.focus();
}

function closeRejectDialog() {
  if (state.reject.loading) return;
  state.reject = { open: false, userId: null, loading: false, error: '' };
  const dlg = $('#dlg-reject');
  if (dlg.open) dlg.close();
}

function renderRejectDialog() {
  const r = state.reject;
  const loading = r.loading;
  const submit = $('#btn-reject-submit');
  submit.disabled = loading;
  submit.innerHTML = loading ? '<span class="spinner" aria-hidden="true"></span>驳回中…' : '确认驳回';
  $('#btn-reject-cancel').disabled = loading;
  $('#btn-reject-close').disabled = loading;
  $('#reject-reason').disabled = loading;
  const err = $('#reject-error');
  err.classList.toggle('show', Boolean(r.error));
  err.querySelector('span').textContent = r.error || '请填写 1–200 字的驳回原因';
  $('#wrap-reject-reason').classList.toggle('has-error', Boolean(r.error));
}

function submitReject(event) {
  event.preventDefault();
  const r = state.reject;
  if (r.loading) return;
  const textarea = $('#reject-reason');
  const reason = textarea.value.trim();
  if (reason.length < 1 || reason.length > 200) {
    r.error = '请填写 1–200 字的驳回原因';
    renderRejectDialog();
    textarea.focus();
    return;
  }
  r.loading = true;
  r.error = '';
  renderRejectDialog();
  const userId = r.userId;
  setTimeout(() => {
    const target = getUser(userId);
    if (!target) { closeRejectDialog(); return; }
    if (state.demoConflictNext) {
      state.demoConflictNext = false;
      state.reject.loading = false;
      state.reject.error = '当前账号状态不允许该操作（42247）';
      renderRejectDialog();
      renderAll();
      return;
    }
    if (target.status !== STATUS.PENDING) {
      state.reject.loading = false;
      state.reject.error = '当前账号状态不允许该操作（42247）';
      renderRejectDialog();
      renderAll();
      return;
    }
    target.status = STATUS.REJECTED;
    target.rejectReason = reason;
    markPendingReadForBiz(target.id);
    toast('已驳回');
    announce(`已驳回账号 ${target.username}`);
    state.reject = { open: false, userId: null, loading: false, error: '' };
    state.highlightUserId = null;
    const dlg = $('#dlg-reject');
    if (dlg.open) dlg.close();
    renderAll();
  }, 320);
}

/* ============================================================
   会话切换 / 退出
   ============================================================ */
function signInAsId(userId, silent = false) {
  const user = getUser(userId);
  if (!user) return;
  state.sessionUserId = user.id;
  state.authMode = 'login';
  state.loginAlert = null;
  state.loginErrors = {};
  state.registerErrors = {};
  state.route = 'home';
  resetDrawerState();
  syncHash();
  renderAll();
  if (!silent) toast(`已切换为${ROLE_LABEL[user.role]} ${user.username} 视角`);
}

function logoutToAuth(mode = 'login') {
  closeDrawerImmediate();
  state.sessionUserId = null;
  state.authMode = mode;
  state.route = mode;
  state.loginAlert = null;
  state.loginErrors = {};
  state.registerErrors = {};
  $('#form-login').reset();
  $('#form-register').reset();
  state.confirm = { open: false, action: null, userId: null, loading: false };
  state.reject = { open: false, userId: null, loading: false, error: '' };
  syncHash();
  renderAll();
  $('#user-menu-pop').hidden = true;
  $('#user-chip').setAttribute('aria-expanded', 'false');
  if (mode === 'register') $('#reg-username').focus();
  else $('#login-account').focus();
}

function handleLogout() {
  logoutToAuth('login');
  toast('已退出登录');
}

/* ============================================================
   事件绑定
   ============================================================ */
function bindStaticEvents() {
  // 登录 / 注册 tab
  $('#tab-login').addEventListener('click', () => { if (state.authMode !== 'login') setAuthMode('login'); });
  $('#tab-register').addEventListener('click', () => { if (state.authMode !== 'register') setAuthMode('register'); });
  $('.tablist').addEventListener('keydown', (e) => {
    const tabs = [$('#tab-login'), $('#tab-register')];
    const i = tabs.indexOf(document.activeElement);
    if (i < 0) return;
    let next = null;
    if (e.key === 'ArrowRight' || e.key === 'ArrowLeft') next = tabs[(i + 1) % tabs.length];
    if (e.key === 'Home') next = tabs[0];
    if (e.key === 'End') next = tabs[tabs.length - 1];
    if (next) { e.preventDefault(); next.focus(); next.click(); }
  });

  $('#form-login').addEventListener('submit', handleLoginSubmit);
  $('#form-register').addEventListener('submit', handleRegisterSubmit);
  $('#btn-login').addEventListener('click', handleLoginSubmit);
  $('#btn-register').addEventListener('click', handleRegisterSubmit);
  for (const form of [$('#form-login'), $('#form-register')]) {
    form.addEventListener('keydown', (e) => {
      if (e.key === 'Enter' && !e.isComposing && e.target.tagName === 'INPUT') {
        e.preventDefault();
        form.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }));
      }
    });
  }
  clearFieldErrorsOnInput();

  // 显示 / 隐藏密码
  for (const btn of $$('[data-toggle-pw]')) {
    btn.addEventListener('click', () => {
      const input = document.getElementById(btn.dataset.togglePw);
      const show = input.type === 'password';
      input.type = show ? 'text' : 'password';
      btn.setAttribute('aria-pressed', String(show));
      btn.setAttribute('aria-label', show ? '隐藏密码' : '显示密码');
      btn.innerHTML = icon(show ? 'i-eye-off' : 'i-eye');
    });
  }

  // 演示账号填充 / 直达
  for (const chip of $$('.account-chip')) {
    chip.addEventListener('click', () => {
      if (state.authMode !== 'login') setAuthMode('login');
      fillDemoAccount(chip.dataset.account);
    });
  }
  for (const btn of $$('[data-demo-direct]')) {
    btn.addEventListener('click', () => {
      if (btn.dataset.demoDirect === 'admin') {
        signInAsId(1, true);
        navigate('admin-users', { setQuery: true, status: '2', keyword: '', page: 1 });
      } else {
        signInAsId(2, true);
      }
    });
  }

  // 侧边导航 / 无权限返回
  for (const link of $$('.nav-link')) {
    link.addEventListener('click', () => {
      if (link.dataset.route === 'home') navigate('home');
      else navigate('admin-users');
    });
  }
  $('#btn-forbidden-home').addEventListener('click', () => navigate('home'));

  // 角色切换
  $('#role-switch').addEventListener('change', (e) => {
    const target = getUser(Number(e.target.value));
    if (!target) return;
    if (target.status !== STATUS.NORMAL) {
      renderShell();
      toast(`账号 ${target.username} 当前为「${STATUS_META[target.status].label}」，无法登录`, 'err');
      return;
    }
    signInAsId(target.id);
  });

  // 用户菜单
  const chip = $('#user-chip');
  const menu = $('#user-menu-pop');
  chip.addEventListener('click', (e) => {
    e.stopPropagation();
    const open = menu.hidden;
    menu.hidden = !open;
    chip.setAttribute('aria-expanded', String(open));
  });
  $('#btn-logout').addEventListener('click', handleLogout);
  document.addEventListener('click', (e) => {
    if (!e.target.closest('.account-area')) {
      menu.hidden = true;
      chip.setAttribute('aria-expanded', 'false');
    }
  });
  document.addEventListener('keydown', (e) => {
    if (e.key === 'Escape' && !menu.hidden) {
      menu.hidden = true;
      chip.setAttribute('aria-expanded', 'false');
      chip.focus();
    }
  });

  // 消息铃铛与抽屉
  $('#btn-bell').addEventListener('click', () => {
    if (state.drawer.open) closeDrawer();
    else openDrawer();
  });
  $('#btn-drawer-close').addEventListener('click', closeDrawer);
  $('#drawer-mask').addEventListener('click', closeDrawer);
  $('#btn-read-all').addEventListener('click', markAllMessagesRead);
  document.addEventListener('keydown', (e) => {
    if (e.key !== 'Escape' || !state.drawer.open) return;
    const confirmDlg = $('#dlg-confirm');
    const rejectDlg = $('#dlg-reject');
    if (confirmDlg.open || rejectDlg.open) return;
    closeDrawer();
  });

  // 首页快捷按钮
  $('#btn-go-register').addEventListener('click', () => logoutToAuth('register'));
  $('#btn-go-auth').addEventListener('click', () => logoutToAuth('login'));
  $('#btn-open-drawer').addEventListener('click', openDrawer);
  $('#btn-go-admin').addEventListener('click', () => {
    if (!isAdminUser(currentUser())) {
      toast('当前为普通用户视角，无权限访问用户管理', 'err');
      return;
    }
    navigate('admin-users');
  });
  $('#btn-demo-msg-fail').addEventListener('click', () => {
    state.demoFailNextList = true;
    openDrawer();
  });
  $('#btn-demo-conflict').addEventListener('click', () => {
    state.demoConflictNext = !state.demoConflictNext;
    renderHome();
    toast(state.demoConflictNext
      ? '已开启：下一次审核操作将返回「当前账号状态不允许该操作」（42247）'
      : '已取消模拟审核状态冲突');
  });

  // 管理端筛选 / 刷新 / 清空
  const applyAdminFilters = (e) => {
    if (e) e.preventDefault();
    state.admin.id = '';
    state.admin.keyword = $('#flt-keyword').value.trim();
    state.admin.status = $('#flt-status').value;
    state.admin.page = 1;
    state.highlightUserId = null;
    syncHash();
    renderAll();
    window.scrollTo(0, 0);
  };
  $('#form-filter').addEventListener('submit', applyAdminFilters);
  $('#btn-filter-search').addEventListener('click', applyAdminFilters);
  $('#flt-keyword').addEventListener('keydown', (e) => {
    if (e.key === 'Enter' && !e.isComposing) {
      e.preventDefault();
      applyAdminFilters();
    }
  });
  $('#btn-reset').addEventListener('click', () => {
    state.admin.id = '';
    state.admin.keyword = '';
    state.admin.status = '';
    state.admin.page = 1;
    state.highlightUserId = null;
    syncHash();
    renderAll();
  });
  $('#btn-refresh').addEventListener('click', () => {
    renderAll();
  });
  $('#btn-empty-clear').addEventListener('click', () => {
    state.admin.id = '';
    state.admin.keyword = '';
    state.admin.status = '';
    state.admin.page = 1;
    state.highlightUserId = null;
    syncHash();
    renderAll();
  });

  // 确认弹窗
  $('#btn-confirm-cancel').addEventListener('click', closeConfirm);
  $('#btn-confirm-ok').addEventListener('click', submitConfirm);
  $('#dlg-confirm').addEventListener('cancel', (e) => {
    if (state.confirm.loading) { e.preventDefault(); return; }
    state.confirm = { open: false, action: null, userId: null, loading: false };
  });

  // 驳回弹窗
  $('#btn-reject-close').addEventListener('click', closeRejectDialog);
  $('#btn-reject-cancel').addEventListener('click', closeRejectDialog);
  $('#form-reject').addEventListener('submit', submitReject);
  $('#btn-reject-submit').addEventListener('click', submitReject);
  const rejectTextarea = $('#reject-reason');
  rejectTextarea.addEventListener('keydown', (e) => {
    if (e.key === 'Enter' && (e.ctrlKey || e.metaKey) && !e.isComposing) {
      e.preventDefault();
      submitReject(e);
    }
  });
  rejectTextarea.addEventListener('input', () => {
    $('#reject-counter').textContent = `${rejectTextarea.value.length} / 200`;
    if (state.reject.error) {
      state.reject.error = '';
      $('#reject-error').classList.remove('show');
      $('#wrap-reject-reason').classList.remove('has-error');
    }
  });
  $('#dlg-reject').addEventListener('cancel', (e) => {
    if (state.reject.loading) { e.preventDefault(); return; }
    state.reject = { open: false, userId: null, loading: false, error: '' };
  });
}

/* ============================================================
   地址栏同步与初始化
   ============================================================ */
function initRouteFromLocation() {
  const { path, params } = parseHash();
  const demo = new URLSearchParams(location.search).get('demo') || params.get('demo');
  params.delete('demo');
  if (demo === 'admin' || demo === 'user') {
    const uid = demo === 'admin' ? 1 : 2;
    state.sessionUserId = uid;
    if (path === 'admin/users') {
      parseAdminQuery(params);
      state.route = isAdminUser(getUser(uid)) ? 'admin-users' : 'forbidden';
    } else {
      state.route = 'home';
    }
    syncHash();
    if (new URLSearchParams(location.search).has('demo')) {
      try {
        history.replaceState(history.state, '', location.pathname + location.hash);
      } catch { /* file:// 等环境无法改写查询参数时保留，仅影响刷新 */ }
    }
    return;
  }
  if (!state.sessionUserId) {
    state.authMode = path === 'register' ? 'register' : 'login';
    state.route = state.authMode;
    syncHash();
  }
}

window.addEventListener('hashchange', () => {
  if (ignoreHashChange) { ignoreHashChange = false; return; }
  const { path, params } = parseHash();
  if (!state.sessionUserId) {
    state.authMode = path === 'register' ? 'register' : 'login';
    state.route = state.authMode;
    renderAuthState();
    return;
  }
  if (path === 'admin/users') {
    if (!isAdminUser(currentUser())) {
      state.route = 'forbidden';
    } else {
      parseAdminQuery(params);
      state.route = 'admin-users';
    }
    closeDrawer();
    renderAll();
    return;
  }
  if (path === 'login' || path === 'register') return;
  state.route = 'home';
  renderAll();
});

/* 底部区摆放：桌面消息铃铛与账号区在侧栏左下角，窄屏（<768px，与正式外壳 MOBILE_QUERY 一致）移到顶栏右侧 */
const mobileMq = window.matchMedia('(max-width: 767px)');
function placeFooterControls() {
  const area = $('#account-area');
  const bell = $('#btn-bell');
  if (!area || !bell) return;
  const mobile = mobileMq.matches;
  const areaTarget = mobile ? $('#topbar-account-slot') : $('#sider-foot');
  const bellTarget = mobile ? $('#topbar-tools-slot') : $('#sider-foot');
  if (area.parentElement !== areaTarget) areaTarget.append(area);
  if (bell.parentElement !== bellTarget) bellTarget.insertBefore(bell, bellTarget.firstChild);
  area.dataset.placement = mobile ? 'topbar' : 'sider';
  bell.dataset.placement = mobile ? 'topbar' : 'sider';
  $('#user-menu-pop').hidden = true;
  $('#user-chip').setAttribute('aria-expanded', 'false');
}

function init() {
  placeFooterControls();
  mobileMq.addEventListener('change', placeFooterControls);
  bindStaticEvents();
  initRouteFromLocation();
  renderAll();
}

init();
