/* Vespera web app: vanilla JS, talks to the Vespera control API. */
(function () {
  'use strict';

  // The API host is api-vespera.mzcy.dev. Each web host also proxies /api/
  // to the same server. Users can change the URL on the login screen.
  const DEFAULT_API = 'https://api-vespera.mzcy.dev/';
  const LS = { token: 'vespera_web_token', user: 'vespera_web_user', base: 'vespera_web_base' };

  const app = document.getElementById('app');

  // Login uses an HttpOnly cookie set by the server. Old versions stored a token here.
  localStorage.removeItem(LS.token);
  let username = localStorage.getItem(LS.user) || '';
  let baseUrl = localStorage.getItem(LS.base) || DEFAULT_API;

  const state = {
    view: 'login',
    tab: 'discover',
    characters: [],
    query: '',
    tabError: null,
    memoryRows: [{ key: '', value: '' }],
    createImage: null,
    createImageUrl: null,
    createBusy: false,
    createName: '',
    createDesc: '',
    createFirst: '',
    generatingImageId: null,
    currentCharacter: null,
    currentChat: null,
    messages: [],
    busy: false,
    pendingUser: null,
    streamText: null,
    chatError: null,
    editingPersona: null,
    templates: [],
    messageResults: [],
  };

  const imgUrls = new Map();

  /* ---------- helpers ---------- */
  function esc(s) {
    return String(s == null ? '' : s).replace(/[&<>"']/g, function (c) {
      return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c];
    });
  }

  // *text* = cursive (italic), **text** = bold, __text__ = underlined.
  function fmt(s) {
    let h = esc(s);
    h = h.replace(/\*\*([^*]+?)\*\*/g, '<strong>$1</strong>');
    h = h.replace(/\*([^*]+?)\*/g, '<em>$1</em>');
    h = h.replace(/__([^_]+?)__/g, '<u>$1</u>');
    return h;
  }

  /* ---------- emoji + symbol pickers for long text fields ---------- */
  const EMOJIS = ['😀','😃','😄','😁','😆','😅','😂','🤣','😊','😇','🙂','🙃','😉','😌','😍','🥰','😘','😗','😙','😚','😋','😛','😝','😜','🤪','🤨','🧐','🤓','😎','🥳','🤩','😏','😒','😞','😔','😟','😕','🙁','😣','😖','😫','😩','🥺','😢','😭','😤','😠','😡','🤬','🤯','😳','🥵','🥶','😱','😨','😰','😥','😓','🤗','🤔','🤭','🤫','😶','😐','😑','😬','🙄','😯','😲','🥱','😴','🤤','😪','😵','🤐','🥴','🤢','🤮','🤧','😷','🤒','🤕','😈','👿','👻','💀','👽','🤖','❤️','🧡','💛','💚','💙','💜','🖤','💕','💔','✨','⭐','🌙','☀️','🔥','💧','🌸','🌹','🍀','🎵','🎶','🎉','🎁','🔮','🕯️','🍰','☕','🍷'];
  const SYMBOLS = ['★','☆','✦','✧','✩','✪','✫','✬','✭','✮','✯','✰','❀','✿','❁','❃','❋','☀','☁','☂','☃','☾','☽','♠','♣','♥','♦','♡','♢','♤','♧','♪','♫','♬','♭','♮','♯','✓','✔','✕','✖','✗','✘','→','←','↑','↓','↔','⇒','⇐','⇔','•','◦','▪','▫','◆','◇','○','●','◉','□','■','▲','▼','►','◄','※','§','¶','†','‡','‰','°','±','×','÷','≠','≤','≥','≈','∞','√','∑','∏','∫','∂','∆','π','Ω','α','β','γ','δ','ε','ζ','η','θ','λ','μ','σ','τ','φ','χ','ψ','ω','Ж','Д','Я','ж','д','я','山','月','火','水','木','金','土','日','花','愛','心','夢','星','©','®','™','€','£','¥','¢','¿','¡','«','»','“','”','‘','’','…','—','–','·','〜','々'];

  function insertAtCursor(ta, text) {
    const start = ta.selectionStart == null ? ta.value.length : ta.selectionStart;
    const end = ta.selectionEnd == null ? ta.value.length : ta.selectionEnd;
    ta.value = ta.value.slice(0, start) + text + ta.value.slice(end);
    const pos = start + text.length;
    ta.focus();
    try { ta.setSelectionRange(pos, pos); } catch (e) { /* ignore */ }
    ta.dispatchEvent(new Event('input', { bubbles: true }));
  }

  function attachPickers(ta) {
    if (!ta || ta.dataset.pickers === '1') return;
    ta.dataset.pickers = '1';
    const tools = document.createElement('div');
    tools.className = 'picker-tools';
    tools.innerHTML =
      '<button class="pick-toggle" type="button" data-pick="emoji">😊 Emoji</button>' +
      '<button class="pick-toggle" type="button" data-pick="symbol">✦ Symbols</button>' +
      '<div class="picker-panel" style="display:none"></div>';
    ta.insertAdjacentElement('afterend', tools);
    const panel = tools.querySelector('.picker-panel');
    function open(kind) {
      const list = kind === 'emoji' ? EMOJIS : SYMBOLS;
      panel.innerHTML = '<div class="picker-grid">' + list.map(function (ch) {
        return '<button class="pick-key" type="button" data-ch="' + esc(ch) + '">' + esc(ch) + '</button>';
      }).join('') + '</div>';
      panel.style.display = panel.style.display === 'none' ? 'block' : 'none';
      panel.dataset.kind = kind;
    }
    tools.querySelector('[data-pick="emoji"]').addEventListener('click', function (e) {
      e.stopPropagation();
      if (panel.style.display !== 'none' && panel.dataset.kind === 'emoji') panel.style.display = 'none';
      else { panel.style.display = 'none'; open('emoji'); }
    });
    tools.querySelector('[data-pick="symbol"]').addEventListener('click', function (e) {
      e.stopPropagation();
      if (panel.style.display !== 'none' && panel.dataset.kind === 'symbol') panel.style.display = 'none';
      else { panel.style.display = 'none'; open('symbol'); }
    });
    panel.addEventListener('click', function (e) {
      e.stopPropagation();
      const btn = e.target.closest('[data-ch]');
      if (btn) insertAtCursor(ta, btn.dataset.ch);
    });
  }

  document.addEventListener('click', function (e) {
    document.querySelectorAll('.picker-panel').forEach(function (panel) {
      if (!panel.parentNode || !panel.parentNode.contains(e.target)) panel.style.display = 'none';
    });
  });

  function normalizeBase(raw) {
    let t = String(raw || '').trim().replace(/\/+$/, '');
    if (!t) t = DEFAULT_API.replace(/\/$/, '');
    if (!/^https?:\/\//.test(t)) t = 'https://' + t;
    return t + '/';
  }

  function charById(id) {
    return state.characters.find(function (c) { return c.id === id; }) || null;
  }

  function avatarHtml(character, size) {
    const c = character || {};
    const px = size || 48;
    const img = c.avatarUrl && c.id ? '<img data-avatar="' + esc(c.id) + '" alt="">' : '';
    const initial = esc(((c.name || '?').trim().slice(0, 1) || '?').toUpperCase());
    return '<div class="avatar" style="width:' + px + 'px;height:' + px + 'px;font-size:' + Math.round(px * 0.4) + 'px">' +
      img + '<span>' + initial + '</span></div>';
  }

  async function characterImageUrl(id) {
    if (imgUrls.has(id)) return imgUrls.get(id);
    try {
      const res = await fetch(baseUrl.replace(/\/$/, '') + '/api/v1/characters/' + encodeURIComponent(id) + '/image', {
        credentials: 'include',
      });
      if (!res.ok) return null;
      const url = URL.createObjectURL(await res.blob());
      imgUrls.set(id, url);
      return url;
    } catch (e) {
      return null;
    }
  }

  async function hydrateAvatars(root) {
    const nodes = Array.prototype.slice.call((root || app).querySelectorAll('img[data-avatar]'));
    nodes.forEach(function (img) {
      if (img.dataset.loading) return;
      img.dataset.loading = '1';
      const id = img.dataset.avatar;
      if (!id) return;
      characterImageUrl(id).then(function (url) {
        if (url) img.src = url;
      });
    });
  }

  function emptyHint(title, text) {
    return '<div class="empty"><div class="mark">V</div><div class="empty-title">' + esc(title) +
      '</div><div class="empty-text">' + esc(text) + '</div></div>';
  }

  function spinner() {
    return '<div class="center"><div class="spinner"></div></div>';
  }

  function clearSession() {
    username = '';
    localStorage.removeItem(LS.token);
    localStorage.removeItem(LS.user);
    imgUrls.clear();
    state.characters = [];
  }

  async function doLogout() {
    try { await api('/api/v1/auth/logout', { method: 'POST', public: true }); } catch (e) { /* ignore */ }
    clearSession();
    state.tab = 'discover';
    state.view = 'login';
    render();
  }

  /* ---------- API ---------- */
  async function api(path, opts) {
    opts = opts || {};
    const url = baseUrl.replace(/\/$/, '') + path;
    const headers = {};
    let body = opts.body;
    if (body != null && !(body instanceof FormData) && typeof body !== 'string') {
      headers['Content-Type'] = 'application/json';
      body = JSON.stringify(body);
    }
    let res;
    try {
      res = await fetch(url, { method: opts.method || 'GET', headers: headers, body: body, credentials: 'include' });
    } catch (e) {
      throw new Error('Cannot reach the server. Check the URL and your connection.');
    }
    if (res.status === 401 && !opts.public) {
      clearSession();
      state.view = 'login';
      render();
      throw new Error('Session expired. Log in again.');
    }
    if (!res.ok) {
      let msg = null;
      try {
        const t = await res.text();
        try {
          const j = JSON.parse(t);
          msg = j.message;
        } catch (e) {
          msg = t;
        }
      } catch (e) { /* ignore */ }
      if (!msg) {
        msg = res.status === 401 ? 'Wrong username or password.' :
          res.status === 409 ? 'The owner account already exists. Log in instead.' :
            'Server error (' + res.status + ').';
      }
      throw new Error(msg);
    }
    if (res.status === 204) return null;
    const ct = res.headers.get('content-type') || '';
    if (ct.indexOf('application/json') >= 0) return res.json();
    return res.text();
  }

  async function stream(path, body, onDelta) {
    const url = baseUrl.replace(/\/$/, '') + path;
    const headers = {};
    const init = { method: 'POST', headers: headers, credentials: 'include' };
    if (body !== undefined) {
      headers['Content-Type'] = 'application/json';
      init.body = JSON.stringify(body);
    }
    let res;
    try {
      res = await fetch(url, init);
    } catch (e) {
      throw new Error('Cannot reach the server. Check your connection.');
    }
    if (res.status === 401) {
      clearSession();
      state.view = 'login';
      render();
      throw new Error('Session expired. Log in again.');
    }
    if (!res.ok) {
      let msg = '';
      try {
        const t = await res.text();
        try { msg = JSON.parse(t).message; } catch (e) { msg = t; }
      } catch (e) { /* ignore */ }
      throw new Error(msg || 'Server error (' + res.status + ').');
    }
    const reader = res.body.getReader();
    const dec = new TextDecoder();
    let buf = '';
    let result = null;
    let err = null;
    while (true) {
      const chunk = await reader.read();
      if (chunk.done) break;
      buf += dec.decode(chunk.value, { stream: true });
      let sep;
      while ((sep = buf.indexOf('\n\n')) >= 0) {
        const block = buf.slice(0, sep);
        buf = buf.slice(sep + 2);
        let event = 'message';
        let data = '';
        block.split(/\r?\n/).forEach(function (line) {
          if (line.indexOf('event:') === 0) event = line.slice(6).trim();
          else if (line.indexOf('data:') === 0) data += line.slice(5).trim();
        });
        if (!data) continue;
        let payload;
        try { payload = JSON.parse(data); } catch (e) { payload = data; }
        if (event === 'delta') onDelta(payload && payload.text ? payload.text : '');
        else if (event === 'done') result = payload;
        else if (event === 'error') err = new Error((payload && payload.message) || 'Reply failed');
      }
    }
    if (err) throw err;
    return result;
  }

  /* ---------- dialogs ---------- */
  function confirmDialog(title, text, okLabel, onOk) {
    const wrap = document.createElement('div');
    wrap.className = 'overlay';
    wrap.innerHTML = '<div class="dialog"><h3>' + esc(title) + '</h3><p>' + esc(text) +
      '</p><div class="dialog-actions"><button class="link" data-x="cancel">Cancel</button>' +
      '<button class="btn danger" data-x="ok">' + esc(okLabel) + '</button></div></div>';
    document.body.appendChild(wrap);
    wrap.addEventListener('click', function (e) {
      if (e.target === wrap || e.target.dataset.x === 'cancel') wrap.remove();
      if (e.target.dataset.x === 'ok') { wrap.remove(); onOk(); }
    });
  }

  function noteDialog(initial, onSave) {
    const wrap = document.createElement('div');
    wrap.className = 'overlay';
    wrap.innerHTML = '<div class="dialog"><h3>Author note</h3>' +
      '<p>Guides the character for this chat. Leave empty to use the character default.</p>' +
      '<textarea id="note-text">' + esc(initial || '') + '</textarea>' +
      '<div class="dialog-actions"><button class="link" data-x="cancel">Cancel</button>' +
      '<button class="link" data-x="ok">Save</button></div></div>';
    document.body.appendChild(wrap);
    attachPickers(wrap.querySelector('#note-text'));
    wrap.addEventListener('click', function (e) {
      if (e.target === wrap || e.target.dataset.x === 'cancel') wrap.remove();
      if (e.target.dataset.x === 'ok') {
        const value = wrap.querySelector('#note-text').value;
        wrap.remove();
        onSave(value);
      }
    });
  }

  /* ---------- navigation ---------- */
  function go(view) {
    state.view = view;
    render();
  }

  async function loadCharacters() {
    state.characters = await api('/api/v1/characters');
  }

  /* ---------- login ---------- */
  function renderLogin() {
    app.innerHTML =
      '<div class="login">' +
      '<div class="logo-mark">V</div>' +
      '<h1>Vespera</h1>' +
      '<div class="tagline">Private AI roleplay</div>' +
      '<form class="card" id="login-form">' +
      '<label class="field"><span>Server URL</span><input id="f-server" value="' + esc(baseUrl) + '" autocomplete="url"></label>' +
      '<label class="field"><span>Username</span><input id="f-user" autocomplete="username"></label>' +
      '<label class="field"><span>Password</span><input id="f-pass" type="password" autocomplete="current-password"></label>' +
      '<label class="field" id="f-code-row" style="display:none"><span>Authenticator code</span><input id="f-code" inputmode="numeric" autocomplete="one-time-code" placeholder="6-digit code or recovery code"></label>' +
      '<div class="error" id="login-err" style="display:none"></div>' +
      '<button class="btn" type="submit" id="btn-login">Log in</button>' +
      '<button class="btn ghost" type="button" id="btn-register">Create owner account</button>' +
      '</form>' +
      '<p class="hint">Create owner account works only when no user exists yet.</p>' +
      '</div>';

    app.querySelector('#login-form').addEventListener('submit', function (e) {
      e.preventDefault();
      doAuth(false);
    });
    app.querySelector('#btn-register').addEventListener('click', function () { doAuth(true); });
  }

  async function doAuth(register) {
    const server = app.querySelector('#f-server').value;
    const user = app.querySelector('#f-user').value.trim();
    const pass = app.querySelector('#f-pass').value;
    const errBox = app.querySelector('#login-err');
    function showErr(msg) {
      errBox.textContent = msg;
      errBox.style.display = 'block';
    }
    if (!user || !pass) return showErr('Enter a username and password.');
    if (register && pass.length < 8) return showErr('The password needs at least 8 characters.');
    const buttons = app.querySelectorAll('#login-form button');
    buttons.forEach(function (b) { b.disabled = true; });
    errBox.style.display = 'none';
    try {
      baseUrl = normalizeBase(server);
      const codeEl = app.querySelector('#f-code');
      const code = codeEl ? codeEl.value.trim() : '';
      const body = { username: user, password: pass };
      if (!register && code) body.code = code;
      const resp = await api('/api/v1/auth/' + (register ? 'register' : 'login'), {
        method: 'POST',
        body: body,
        public: true,
      });
      if (resp && resp.twoFactorRequired) {
        const row = app.querySelector('#f-code-row');
        row.style.display = 'block';
        codeEl.focus();
        app.querySelector('#btn-login').textContent = 'Verify code';
        buttons.forEach(function (b) { b.disabled = false; });
        return;
      }
      username = (resp && resp.username) || user;
      localStorage.setItem(LS.user, username);
      localStorage.setItem(LS.base, baseUrl);
      state.tab = 'discover';
      state.view = 'tabs';
      try { await loadCharacters(); } catch (e) { /* tabs will show the error */ }
      render();
      maybeOpenSharedLink();
    } catch (e) {
      showErr(e.message);
      buttons.forEach(function (b) { b.disabled = false; });
    }
  }

  /* ---------- icons ---------- */
  const ICONS = {
    sparkles: 'M19 9l1.25-2.75L23 5l-2.75-1.25L19 1l-1.25 2.75L15 5l2.75 1.25L19 9zm-7.5.5L9 4 6.5 9.5 1 12l5.5 2.5L9 20l2.5-5.5L17 12l-5.5-2.5zM19 15l-1.25 2.75L15 19l2.75 1.25L19 23l1.25-2.75L23 19l-2.75-1.25L19 15z',
    search: 'M15.5 14h-.79l-.28-.27A6.471 6.471 0 0 0 16 9.5 6.5 6.5 0 1 0 9.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z',
    add: 'M13 7h-2v4H7v2h4v4h2v-4h4v-2h-4V7zm-1-5C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm0 18c-4.41 0-8-3.59-8-8s3.59-8 8-8 8 3.59 8 8-3.59 8-8 8z',
    chat: 'M20 2H4c-1.1 0-2 .9-2 2v18l4-4h14c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2z',
    person: 'M12 12c2.21 0 4-1.79 4-4s-1.79-4-4-4-4 1.79-4 4 1.79 4 4 4zm0 2c-2.67 0-8 1.34-8 4v2h16v-2c0-2.66-5.33-4-8-4z',
    back: 'M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20v-2z',
    trash: 'M6 19c0 1.1.9 2 2 2h8c1.1 0 2-.9 2-2V7H6v12zM19 4h-3.5l-1-1h-5l-1 1H5v2h14V4z',
    edit: 'M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04c.39-.39.39-1.02 0-1.41l-2.34-2.34a.9959.9959 0 0 0-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z',
    send: 'M2.01 21L23 12 2.01 3 2 10l15 2-15 2z',
    refresh: 'M17.65 6.35A7.958 7.958 0 0 0 12 4c-4.42 0-7.99 3.58-7.99 8s3.57 8 7.99 8c3.73 0 6.84-2.55 7.73-6h-2.08A5.99 5.99 0 0 1 12 18c-3.31 0-6-2.69-6-6s2.69-6 6-6c1.66 0 3.14.69 4.22 1.78L13 11h7V4l-2.35 2.35z',
    download: 'M19 9h-4V3H9v6H5l7 7 7-7zM5 18v2h14v-2H5z',
    share: 'M18 16.08c-.76 0-1.44.3-1.96.77L8.91 12.7c.05-.23.09-.46.09-.7s-.04-.47-.09-.7l7.05-4.11c.54.5 1.25.81 2.04.81 1.66 0 3-1.34 3-3s-1.34-3-3-3-3 1.34-3 3c0 .24.04.47.09.7L8.04 9.81C7.5 9.31 6.79 9 6 9c-1.66 0-3 1.34-3 3s1.34 3 3 3c.79 0 1.5-.31 2.04-.81l7.12 4.16c-.05.21-.08.43-.08.65 0 1.61 1.31 2.92 2.92 2.92s2.92-1.31 2.92-2.92-1.31-2.92-2.92-2.92z',
  };

  function svg(name) {
    return '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="' + ICONS[name] + '"/></svg>';
  }

  /* ---------- tabs shell ---------- */
  const TABS = [
    { id: 'discover', label: 'Discover', icon: 'sparkles' },
    { id: 'search', label: 'Search', icon: 'search' },
    { id: 'create', label: 'Create', icon: 'add' },
    { id: 'chats', label: 'Chats', icon: 'chat' },
    { id: 'profile', label: 'Profile', icon: 'person' },
  ];

  function renderTabs() {
    const tab = state.tab;
    const html = '<div class="tab-content">' + tabHtml(tab) + '</div>' +
      '<nav class="bottom-nav">' +
      TABS.map(function (t) {
        return '<button class="nav-item' + (t.id === tab ? ' active' : '') + '" data-tab="' + t.id + '">' +
          svg(t.icon) + '<span>' + t.label + '</span></button>';
      }).join('') +
      '<a class="nav-item nav-download" href="/vespera.apk?v=__APK_VERSION__" download aria-label="Download Android app">' +
        svg('download') + '<span>Get app</span></a>' +
      '</nav>';
    app.innerHTML = html;
    app.querySelectorAll('.nav-item[data-tab]').forEach(function (btn) {
      btn.addEventListener('click', function () {
        state.tab = btn.dataset.tab;
        renderTabs();
      });
    });
    mountTab(tab);
  }

  function tabHtml(tab) {
    if (tab === 'discover') {
      return '<div class="searchbar">' + svg('search') +
        '<input id="discover-search" placeholder="Search characters..." value="' + esc(state.query) + '"></div>' +
        '<div id="discover-list">' + spinner() + '</div>';
    }
    if (tab === 'search') {
      return '<div class="header"><div class="title">Search</div><div class="sub">Find a character or a chat message</div></div>' +
        '<div class="searchbar">' + svg('search') +
        '<input id="search-input" placeholder="Search characters and messages" value="' + esc(state.query) + '"></div>' +
        '<div class="scroll-area"><div id="search-list">' + spinner() + '</div>' +
        '<div id="search-messages"></div></div>';
    }
    if (tab === 'create') return createTabHtml();
    if (tab === 'chats') {
      return '<div class="header"><div class="title">Chats</div><div class="sub">All your conversations</div></div>' +
        '<div id="chats-list">' + spinner() + '</div>';
    }
    return '<div class="header"><div class="title">Profile</div></div>' +
      '<div id="profile-body">' + spinner() + '</div>';
  }

  function mountTab(tab) {
    if (tab === 'discover' || tab === 'search') mountCharacterList();
    else if (tab === 'create') mountCreate();
    else if (tab === 'chats') mountChatsList();
    else if (tab === 'profile') mountProfile();
  }

  /* ---------- discover + search lists ---------- */
  function filteredCharacters() {
    const q = state.query.trim().toLowerCase();
    if (!q) return state.characters;
    return state.characters.filter(function (c) {
      const fields = [c.name, c.description, c.firstMessage, c.scenario].concat(c.tags || []);
      return fields.some(function (f) { return f && String(f).toLowerCase().indexOf(q) >= 0; });
    });
  }

  function rowHtml(character) {
    const sub = (character.description && character.description.trim()) ||
      (character.firstMessage && character.firstMessage.trim()) || '';
    return '<div class="row" data-open-character="' + esc(character.id) + '">' +
      avatarHtml(character, 48) +
      '<div class="row-main"><div class="row-title">' + fmt(character.name || 'Unnamed') + '</div>' +
      (sub ? '<div class="row-sub">' + fmt(sub) + '</div>' : '') + '</div></div>';
  }

  function discoverListHtml() {
    if (!state.characters.length) {
      return emptyHint('No characters yet', 'Open the Create tab to make your first one.');
    }
    const list = filteredCharacters();
    if (!list.length) return '<div class="none">No characters match "' + esc(state.query.trim()) + '".</div>';
    const map = new Map();
    list.forEach(function (c) {
      const tag = (c.tags || []).find(function (t) { return t && t.trim(); });
      const section = tag ? tag.trim() : 'Trending';
      if (!map.has(section)) map.set(section, []);
      map.get(section).push(c);
    });
    let keys = Array.from(map.keys());
    keys = keys.filter(function (k) { return k !== 'Trending'; }).concat(keys.filter(function (k) { return k === 'Trending'; }));
    return keys.map(function (key) {
      return '<div class="section-title">' + fmt(key) + '</div>' +
        map.get(key).map(function (c, i) {
          return rowHtml(c) + (i < map.get(key).length - 1 ? '<div class="divider"></div>' : '');
        }).join('');
    }).join('');
  }

  function searchListHtml() {
    if (!state.characters.length) return emptyHint('Nothing to search yet', 'Create a character first.');
    const list = filteredCharacters();
    if (!list.length) return '<div class="none">No characters match "' + esc(state.query.trim()) + '".</div>';
    return list.map(function (c, i) {
      return rowHtml(c) + (i < list.length - 1 ? '<div class="divider"></div>' : '');
    }).join('');
  }

  async function mountCharacterList() {
    const isDiscover = state.tab === 'discover';
    const input = app.querySelector(isDiscover ? '#discover-search' : '#search-input');
    const box = app.querySelector(isDiscover ? '#discover-list' : '#search-list');
    const msgBox = app.querySelector('#search-messages');
    let msgTimer = null;
    let msgSeq = 0;
    async function runMessageSearch() {
      if (!msgBox) return;
      const q = state.query.trim();
      const seq = ++msgSeq;
      if (!q) {
        msgBox.innerHTML = '';
        return;
      }
      msgBox.innerHTML = spinner();
      try {
        const results = await api('/api/v1/search?q=' + encodeURIComponent(q));
        if (seq !== msgSeq) return;
        state.messageResults = results || [];
        if (!results.length) {
          msgBox.innerHTML = '<div class="section-title">Messages</div><div class="none">No messages match "' + esc(q) + '".</div>';
          return;
        }
        msgBox.innerHTML = '<div class="section-title">Messages</div>' + results.map(function (r, i) {
          return '<div class="row" data-open-result="' + i + '">' +
            '<div class="row-main"><div class="row-title">' + fmt(r.characterName || 'Character') +
            ' <span style="color:var(--muted);font-size:.72rem;font-weight:400">' + esc(r.role === 'user' ? 'You' : 'Character') + '</span></div>' +
            '<div class="row-sub">' + fmt(r.snippet || '') + '</div></div></div>' +
            (i < results.length - 1 ? '<div class="divider"></div>' : '');
        }).join('');
        msgBox.querySelectorAll('[data-open-result]').forEach(function (row) {
          row.addEventListener('click', async function () {
            const r = results[Number(row.dataset.openResult)];
            if (!r) return;
            try {
              const chat = await api('/api/v1/chats/' + encodeURIComponent(r.chatId));
              let character = charById(r.characterId);
              if (!character) {
                character = { id: r.characterId, name: r.characterName || 'Character' };
              }
              openChat(character, chat);
            } catch (e) {
              msgBox.innerHTML = '<div class="error">' + esc(e.message) + '</div>';
            }
          });
        });
      } catch (e) {
        if (seq === msgSeq) msgBox.innerHTML = '<div class="error">' + esc(e.message) + '</div>';
      }
    }
    function paint() {
      box.innerHTML = isDiscover ? discoverListHtml() : searchListHtml();
      bindRows(box);
      hydrateAvatars(box);
      if (msgBox) {
        clearTimeout(msgTimer);
        msgTimer = setTimeout(runMessageSearch, 300);
      }
    }
    input.addEventListener('input', function () {
      state.query = input.value;
      paint();
    });
    try {
      if (!state.characters.length) await loadCharacters();
      paint();
    } catch (e) {
      box.innerHTML = '<div class="center"><div class="error">' + esc(e.message) + '</div>' +
        '<button class="btn small" id="retry-char">Retry</button></div>';
      const retry = box.querySelector('#retry-char');
      if (retry) retry.addEventListener('click', function () {
        box.innerHTML = spinner();
        mountCharacterList();
      });
    }
  }

  function bindRows(root) {
    root.querySelectorAll('[data-open-character]').forEach(function (row) {
      row.addEventListener('click', function () {
        openCharacter(charById(row.dataset.openCharacter));
      });
    });
  }

  /* ---------- create tab ---------- */
  function createTabHtml() {
    const name = state.createName || '';
    const desc = state.createDesc || '';
    const first = state.createFirst || '';
    return '<div class="header"><div class="title">Create</div></div>' +
      '<div style="padding:0 16px 8px"><button class="btn ghost small" type="button" id="import-open">Import from share link</button></div>' +
      '<div class="scroll-area"><div class="persona-scroll">' +
      '<label class="persona-avatar create-avatar" id="image-drop" title="Add image">' +
      '<input type="file" accept="image/*" id="c-image" hidden>' +
      '<div id="image-preview" class="avatar-initial"></div></label>' +
      '<div class="avatar-hint">Tap the circle to add an image (PNG, JPEG or WebP, 5 MB max)</div>' +
      '<div class="label">Name</div>' +
      '<input id="c-name" class="p-input" maxlength="80" placeholder="Character name" value="' + esc(name) + '">' +
      '<div class="label">Description</div>' +
      '<textarea id="c-desc" class="p-input" rows="7" placeholder="Who is this character?">' + esc(desc) + '</textarea>' +
      '<div class="counter" id="c-count">' + desc.length + '/' + MAX_DESC + '</div>' +
      '<div class="chips">' + PERSONA_CHIPS.map(function (c, i) {
        return '<button class="chip" type="button" data-chip="' + i + '">+ ' + esc(c.label) + '</button>';
      }).join('') + '</div>' +
      '<div class="label">First Message</div>' +
      '<textarea id="c-first" class="p-input" rows="4" placeholder="What the character says first">' + esc(first) + '</textarea>' +
      '<div class="label">Pre-memories (optional)</div>' +
      '<p class="hint" style="text-align:left;margin:0 0 10px">Facts the character knows before the chat starts, like likes or dislikes.</p>' +
      '<div id="memories"></div>' +
      '<button class="btn ghost small" type="button" id="add-memory">+ Add pre-memory</button>' +
      '<div class="error" id="create-err" style="display:none"></div>' +
      '<button class="btn" type="button" id="create-submit" style="margin-top:18px">Create character</button>' +
      '</div></div>';
  }

  function memoriesHtml() {
    return state.memoryRows.map(function (row, i) {
      return '<div class="memory-row">' +
        '<input placeholder="Key" data-mkey="' + i + '" value="' + esc(row.key) + '">' +
        '<input placeholder="Value" data-mvalue="' + i + '" value="' + esc(row.value) + '">' +
        '<button class="icon-btn" type="button" data-mremove="' + i + '" title="Remove pre-memory">' + svg('trash') + '</button></div>';
    }).join('');
  }

  function mountCreate() {
    const imageInput = app.querySelector('#c-image');
    const preview = app.querySelector('#image-preview');
    const nameInput = app.querySelector('#c-name');
    const descInput = app.querySelector('#c-desc');
    const firstInput = app.querySelector('#c-first');
    const count = app.querySelector('#c-count');
    const errBox = app.querySelector('#create-err');
    attachPickers(descInput);
    attachPickers(firstInput);

    function paintAvatar() {
      if (state.createImageUrl) {
        preview.innerHTML = '<img src="' + state.createImageUrl + '" alt="Selected image">';
      } else {
        preview.textContent = (state.createName || '').trim() ? state.createName.trim().slice(0, 1).toUpperCase() : '+';
      }
    }
    paintAvatar();

    imageInput.addEventListener('change', function () {
      const file = imageInput.files && imageInput.files[0];
      if (!file) return;
      if (state.createImageUrl) URL.revokeObjectURL(state.createImageUrl);
      state.createImage = file;
      state.createImageUrl = URL.createObjectURL(file);
      paintAvatar();
    });
    nameInput.addEventListener('input', function () {
      state.createName = nameInput.value;
      paintAvatar();
    });
    descInput.addEventListener('input', function () {
      if (descInput.value.length > MAX_DESC) descInput.value = descInput.value.slice(0, MAX_DESC);
      state.createDesc = descInput.value;
      count.textContent = descInput.value.length + '/' + MAX_DESC;
    });
    firstInput.addEventListener('input', function () {
      state.createFirst = firstInput.value;
    });
    app.querySelectorAll('[data-chip]').forEach(function (btn) {
      btn.addEventListener('click', function () {
        const chip = PERSONA_CHIPS[Number(btn.dataset.chip)];
        const key = chip.template.split(':')[0] + ':';
        if (descInput.value.toLowerCase().indexOf(key.toLowerCase()) >= 0) return;
        const prefix = descInput.value === '' || /\n$/.test(descInput.value) ? '' : '\n';
        let next = descInput.value + prefix + chip.template;
        if (next.length > MAX_DESC) next = next.slice(0, MAX_DESC);
        descInput.value = next;
        state.createDesc = next;
        count.textContent = next.length + '/' + MAX_DESC;
      });
    });

    const importBtn = app.querySelector('#import-open');
    if (importBtn) importBtn.addEventListener('click', function () { openImportDialog(''); });

    const memBox = app.querySelector('#memories');
    function paintMemories() {
      memBox.innerHTML = memoriesHtml();
      memBox.querySelectorAll('[data-mkey]').forEach(function (inp) {
        inp.addEventListener('input', function () { state.memoryRows[Number(inp.dataset.mkey)].key = inp.value; });
      });
      memBox.querySelectorAll('[data-mvalue]').forEach(function (inp) {
        inp.addEventListener('input', function () { state.memoryRows[Number(inp.dataset.mvalue)].value = inp.value; });
      });
      memBox.querySelectorAll('[data-mremove]').forEach(function (btn) {
        btn.addEventListener('click', function () {
          state.memoryRows.splice(Number(btn.dataset.mremove), 1);
          if (!state.memoryRows.length) state.memoryRows.push({ key: '', value: '' });
          paintMemories();
        });
      });
    }
    paintMemories();

    app.querySelector('#add-memory').addEventListener('click', function () {
      if (state.memoryRows.length >= 20) return;
      state.memoryRows.push({ key: '', value: '' });
      paintMemories();
    });

    app.querySelector('#create-submit').addEventListener('click', async function () {
      const btn = app.querySelector('#create-submit');
      function showErr(msg) {
        errBox.textContent = msg || '';
        errBox.style.display = msg ? 'block' : 'none';
      }
      if (state.createBusy) return;
      const name = nameInput.value.trim();
      const firstMessage = firstInput.value;
      const description = descInput.value.trim();
      if (!name || !firstMessage.trim()) return showErr('Name and first message are required.');
      const fd = new FormData();
      fd.append('name', name);
      fd.append('firstMessage', firstMessage);
      if (description) fd.append('description', description);
      const mem = {};
      state.memoryRows.forEach(function (row) {
        const k = (row.key || '').trim();
        const v = (row.value || '').trim();
        if (k && v) mem[k] = v;
      });
      if (Object.keys(mem).length) fd.append('preMemories', JSON.stringify(mem));
      if (state.createImage) fd.append('image', state.createImage);
      state.createBusy = true;
      btn.disabled = true;
      btn.textContent = 'Creating...';
      showErr('');
      try {
        const created = await api('/api/v1/characters', { method: 'POST', body: fd });
        state.characters.push(created);
        state.memoryRows = [{ key: '', value: '' }];
        if (state.createImageUrl) URL.revokeObjectURL(state.createImageUrl);
        state.createImage = null;
        state.createImageUrl = null;
        state.createName = '';
        state.createDesc = '';
        state.createFirst = '';
        openCharacter(created);
      } catch (e) {
        showErr(e.message);
        btn.disabled = false;
        btn.textContent = 'Create character';
      } finally {
        state.createBusy = false;
      }
    });
  }

  /* ---------- chats tab ---------- */
  async function mountChatsList() {
    const box = app.querySelector('#chats-list');
    try {
      const results = await Promise.all([
        api('/api/v1/chats'),
        state.characters.length ? Promise.resolve(state.characters) : api('/api/v1/characters'),
      ]);
      state.characters = results[1];
      const map = {};
      state.characters.forEach(function (c) { map[c.id] = c; });
      const entries = results[0].map(function (ch) {
        return { chat: ch, character: map[ch.characterId] || null };
      }).sort(function (a, b) {
        return String(b.chat.updatedAt || b.chat.createdAt || '').localeCompare(String(a.chat.updatedAt || a.chat.createdAt || ''));
      });
      if (!entries.length) {
        box.innerHTML = emptyHint('No chats yet', 'Start a new chat from Discovery.');
        return;
      }
      box.innerHTML = '<div class="list-card list-pad">' + entries.map(function (entry) {
        const c = entry.character || { name: entry.chat.title || 'Chat' };
        const name = c.name || (entry.chat.title && entry.chat.title.trim()) || 'Chat';
        const sub = (entry.chat.title && entry.chat.title.trim()) || 'Tap to open';
        return '<div class="chat-row" data-open-chat="' + esc(entry.chat.id) + '">' +
          avatarHtml(c, 52) +
          '<div class="grow"><div class="t">' + fmt(name) + '</div><div class="s">' + fmt(sub) + '</div></div>' +
          '<button class="icon-btn" data-delete-chat="' + esc(entry.chat.id) + '" title="Delete chat">' + svg('trash') + '</button></div>';
      }).join('') + '</div>';
      hydrateAvatars(box);
      box.querySelectorAll('[data-open-chat]').forEach(function (row) {
        row.addEventListener('click', function () {
          const entry = entries.find(function (e) { return e.chat.id === row.dataset.openChat; });
          if (entry && entry.character) openChat(entry.character, entry.chat);
        });
      });
      box.querySelectorAll('[data-delete-chat]').forEach(function (btn) {
        btn.addEventListener('click', function (e) {
          e.stopPropagation();
          const id = btn.dataset.deleteChat;
          confirmDialog('Delete chat?', 'This removes the chat and all its messages.', 'Delete', async function () {
            try {
              await api('/api/v1/chats/' + encodeURIComponent(id), { method: 'DELETE' });
              mountChatsList();
            } catch (err) {
              box.innerHTML = '<div class="center"><div class="error">' + esc(err.message) + '</div></div>';
            }
          });
        });
      });
    } catch (e) {
      box.innerHTML = '<div class="center"><div class="error">' + esc(e.message) + '</div></div>';
    }
  }

  /* ---------- profile tab ---------- */
  function fmtDate(v) {
    if (!v) return '';
    try { return new Date(v).toLocaleString(); } catch (e) { return String(v); }
  }

  function sessionsHtml(sessions) {
    if (!sessions.length) return '<div class="hint" style="text-align:left;margin:0">No active devices.</div>';
    return sessions.map(function (s) {
      return '<div class="device-row" style="display:flex;align-items:center;gap:10px;padding:10px 0;border-bottom:1px solid var(--line)">' +
        '<div style="flex:1;min-width:0">' +
        '<div style="font-weight:600">' + esc(s.device || 'Device') +
        (s.current ? ' <span style="color:var(--primary);font-size:.72rem;font-weight:600">This device</span>' : '') + '</div>' +
        '<div style="color:var(--muted);font-size:.78rem">Signed in: ' + esc(fmtDate(s.createdAt)) + '</div>' +
        '<div style="color:var(--muted);font-size:.78rem">Last active: ' + esc(fmtDate(s.lastSeenAt)) +
        (s.ip ? ' · ' + esc(s.ip) : '') + '</div></div>' +
        '<button class="btn danger small" data-logout-session="' + esc(s.id) + '">Log out</button>' +
        '</div>';
    }).join('');
  }

  function twoFaHtml(enabled) {
    if (enabled) {
      return '<div style="font-weight:600;font-size:.92rem">Two-factor authentication</div>' +
        '<div style="color:var(--muted);font-size:.82rem;margin:4px 0 10px">2FA is on for this account.</div>' +
        '<label class="field"><span>Authenticator code</span><input id="twofa-disable-code" inputmode="numeric" placeholder="6-digit code"></label>' +
        '<div class="error" id="twofa-err" style="display:none"></div>' +
        '<button class="btn danger small" id="twofa-disable">Turn off 2FA</button>';
    }
    return '<div style="font-weight:600;font-size:.92rem">Two-factor authentication</div>' +
      '<div style="color:var(--muted);font-size:.82rem;margin:4px 0 10px">Use an authenticator app (like Google Authenticator, Authy or Aegis) for an extra login code.</div>' +
      '<button class="btn ghost small" id="twofa-setup">Set up 2FA</button>' +
      '<div id="twofa-setup-box" style="display:none;margin-top:12px">' +
      '<p style="color:var(--muted);font-size:.82rem;margin:0 0 8px">Scan this QR code with your authenticator app, or add the key by hand. Then type the 6-digit code it shows.</p>' +
      '<div id="twofa-qr" style="display:flex;justify-content:center;margin:10px 0 12px"><div class="spinner"></div></div>' +
      '<div id="twofa-secret" style="word-break:break-all;background:var(--surface-2);border-radius:10px;padding:10px;font-family:monospace"></div>' +
      '<div id="twofa-uri" style="word-break:break-all;color:var(--muted);font-size:.75rem;margin:8px 0 10px"></div>' +
      '<label class="field"><span>Authenticator code</span><input id="twofa-enable-code" inputmode="numeric" placeholder="6-digit code"></label>' +
      '<button class="btn small" id="twofa-enable">Enable 2FA</button>' +
      '<div id="twofa-recovery" style="display:none;margin-top:12px"></div>' +
      '</div>' +
      '<div class="error" id="twofa-err" style="display:none"></div>';
  }

  async function loadTwoFaQr(box) {
    const holder = box.querySelector('#twofa-qr');
    if (!holder) return;
    try {
      const res = await fetch(baseUrl.replace(/\/$/, '') + '/api/v1/auth/2fa/qr', { credentials: 'include' });
      if (!res.ok) throw new Error('no qr');
      const url = URL.createObjectURL(await res.blob());
      const old = holder.querySelector('img');
      if (old && old.src) URL.revokeObjectURL(old.src);
      holder.innerHTML = '<img alt="2FA QR code" style="width:220px;height:220px;image-rendering:pixelated;border-radius:12px;background:#fff;padding:8px" src="' + url + '">';
    } catch (e) {
      holder.innerHTML = '<div style="color:var(--muted);font-size:.82rem">QR code is not available. Add the key below by hand.</div>';
    }
  }

  function bindTwoFa(box, enabled) {
    const errBox = box.querySelector('#twofa-err');
    function showErr(msg) {
      if (!errBox) return;
      errBox.textContent = msg || '';
      errBox.style.display = msg ? 'block' : 'none';
    }
    if (enabled) {
      const off = box.querySelector('#twofa-disable');
      if (off) off.addEventListener('click', async function () {
        const code = (box.querySelector('#twofa-disable-code').value || '').trim();
        if (!code) return showErr('Enter a code from your authenticator app.');
        try {
          await api('/api/v1/auth/2fa/disable', { method: 'POST', body: { code: code } });
          mountProfile();
        } catch (e) { showErr(e.message); }
      });
      return;
    }
    const setupBtn = box.querySelector('#twofa-setup');
    if (!setupBtn) return;
    setupBtn.addEventListener('click', async function () {
      showErr('');
      try {
        const setup = await api('/api/v1/auth/2fa/setup', { method: 'POST' });
        box.querySelector('#twofa-secret').textContent = setup.secret;
        box.querySelector('#twofa-uri').textContent = setup.otpauthUrl;
        box.querySelector('#twofa-setup-box').style.display = 'block';
        setupBtn.style.display = 'none';
        loadTwoFaQr(box);
      } catch (e) { showErr(e.message); }
    });
    const enableBtn = box.querySelector('#twofa-enable');
    if (enableBtn) enableBtn.addEventListener('click', async function () {
      const code = (box.querySelector('#twofa-enable-code').value || '').trim();
      if (!code) return showErr('Enter the 6-digit code.');
      try {
        const res = await api('/api/v1/auth/2fa/enable', { method: 'POST', body: { code: code } });
        const rec = box.querySelector('#twofa-recovery');
        rec.style.display = 'block';
        rec.innerHTML = '<div style="font-weight:600;margin-bottom:4px">Save these recovery codes</div>' +
          '<div style="color:var(--muted);font-size:.8rem;margin-bottom:6px">Each code works once if you lose your phone.</div>' +
          '<div style="font-family:monospace;line-height:1.7">' + (res.recoveryCodes || []).map(esc).join('<br>') + '</div>';
      } catch (e) { showErr(e.message); }
    });
  }

  function bindDevices(box, sessions) {
    box.querySelectorAll('[data-logout-session]').forEach(function (btn) {
      btn.addEventListener('click', async function () {
        const id = btn.dataset.logoutSession;
        const s = sessions.find(function (x) { return x.id === id; });
        btn.disabled = true;
        try {
          await api('/api/v1/auth/sessions/' + encodeURIComponent(id), { method: 'DELETE' });
          if (s && s.current) {
            clearSession();
            state.tab = 'discover';
            state.view = 'login';
            render();
          } else {
            mountProfile();
          }
        } catch (e) {
          btn.disabled = false;
        }
      });
    });
  }

  async function mountProfile() {
    const box = app.querySelector('#profile-body');
    try {
      const results = await Promise.all([
        api('/api/v1/personas'),
        api('/api/v1/auth/sessions').catch(function () { return []; }),
        api('/api/v1/auth/2fa/status').catch(function () { return { enabled: false }; }),
        api('/api/v1/templates').catch(function () { return []; }),
      ]);
      const personas = results[0];
      const sessions = results[1] || [];
      const twoFa = results[2] || { enabled: false };
      const templates = results[3] || [];
      box.innerHTML =
        '<div style="text-align:center;padding:4px 0 18px">' +
        '<div class="persona-avatar" style="width:104px;height:104px;margin:0 auto 12px">' + esc((username || 'V').slice(0, 1).toUpperCase()) + '</div>' +
        '<div style="font-size:1.25rem;font-weight:700">' + fmt(username || 'Owner') + '</div>' +
        '<div style="color:var(--muted);font-size:.82rem">Owner account</div></div>' +
        '<div class="card" style="margin:0 16px 12px">' +
        '<div style="display:flex;align-items:center;gap:12px">' +
        '<span style="color:var(--primary);width:24px;height:24px;display:inline-block">' + svg('person') + '</span>' +
        '<div><div style="color:var(--muted);font-size:.8rem">Name</div><div style="font-weight:600">' + fmt(username || 'Owner') + '</div></div></div></div>' +
        '<div class="card" style="margin:0 16px 12px">' +
        '<div style="display:flex;align-items:center;justify-content:space-between;margin-bottom:6px">' +
        '<div style="font-weight:600">Personas</div>' +
        '<button class="btn ghost small" id="persona-add">+ Add</button></div>' +
        '<div id="persona-list">' + personaListHtml(personas) + '</div></div>' +
        '<div class="card" style="margin:0 16px 12px">' +
        '<div style="display:flex;align-items:center;justify-content:space-between;margin-bottom:4px">' +
        '<div style="font-weight:600;font-size:.92rem">Prompt templates</div>' +
        '<button class="btn ghost small" id="template-add">+ Add</button></div>' +
        '<div style="color:var(--muted);font-size:.82rem;margin-bottom:8px">Reusable notes and rules. Add one to a chat from the chat note button.</div>' +
        '<div id="template-list">' + templateListHtml(templates) + '</div></div>' +
        '<div class="card" style="margin:0 16px 12px">' + twoFaHtml(twoFa.enabled) + '</div>' +
        '<div class="card" style="margin:0 16px 12px">' +
        '<div style="font-weight:600;font-size:.92rem">Data</div>' +
        '<div style="color:var(--muted);font-size:.82rem;margin:4px 0 10px">Download all characters, personas, chats, messages, lorebooks and templates as one JSON file.</div>' +
        '<button class="btn ghost small" id="export-json">Export data (JSON)</button>' +
        '<div class="error" id="export-err" style="display:none"></div></div>' +
        '<div class="card" style="margin:0 16px 12px">' +
        '<div style="font-weight:600;font-size:.92rem;margin-bottom:4px">Connected devices</div>' +
        sessionsHtml(sessions) + '</div>' +
        '<div class="card" style="margin:0 16px 12px">' +
        '<div style="font-weight:600;font-size:.92rem">Server</div>' +
        '<div style="color:var(--muted);font-size:.82rem;word-break:break-all">' + esc(baseUrl) + '</div></div>' +
        '<div style="padding:8px 16px 0"><button class="btn danger" id="logout-btn">Log out</button>' +
        '<div style="text-align:center;color:var(--muted);font-size:.8rem;margin-top:12px">Vespera &middot; __VERSION_LABEL__ &middot; __GIT_BRANCH__</div></div>';
      bindPersonaList(personas);
      box.querySelector('#persona-add').addEventListener('click', function () { openPersona(null); });
      box.querySelector('#template-add').addEventListener('click', function () { openTemplateDialog(); });
      bindTemplateList(templates);
      box.querySelector('#export-json').addEventListener('click', exportJson);
      bindTwoFa(box, twoFa.enabled);
      bindDevices(box, sessions);
      box.querySelector('#logout-btn').addEventListener('click', doLogout);
    } catch (e) {
      if (state.view !== 'tabs') return;
      box.innerHTML = '<div class="center"><div class="error">' + esc(e.message) + '</div></div>';
    }
  }

  function personaListHtml(personas) {
    if (!personas.length) {
      return '<div style="color:var(--muted);font-size:.85rem">No personas yet. A default "User" persona is added when you start your first chat.</div>';
    }
    return personas.map(function (p) {
      return '<div class="row" data-persona="' + esc(p.id) + '" style="padding:10px 4px">' +
        '<div class="row-main">' +
        '<div class="row-title" style="font-size:.95rem">' + fmt(p.name || 'Persona') +
        (p.isDefault ? ' <span style="color:var(--primary);font-size:.72rem;font-weight:600;margin-left:6px">Default</span>' : '') + '</div>' +
        (p.description ? '<div class="row-sub">' + fmt(p.description) + '</div>' : '') +
        '</div></div>';
    }).join('');
  }

  function templateListHtml(templates) {
    if (!templates.length) {
      return '<div style="color:var(--muted);font-size:.85rem">No templates yet.</div>';
    }
    return templates.map(function (t) {
      return '<div class="row" style="padding:8px 4px">' +
        '<div class="row-main"><div class="row-title" style="font-size:.95rem">' + fmt(t.name || 'Template') + '</div>' +
        (t.text ? '<div class="row-sub">' + fmt(t.text) + '</div>' : '') + '</div>' +
        '<button class="icon-btn" data-delete-template="' + esc(t.id) + '" title="Delete template">' + svg('trash') + '</button></div>';
    }).join('');
  }

  function bindTemplateList(templates) {
    app.querySelectorAll('[data-delete-template]').forEach(function (btn) {
      btn.addEventListener('click', async function () {
        try {
          await api('/api/v1/templates/' + encodeURIComponent(btn.dataset.deleteTemplate), { method: 'DELETE' });
          mountProfile();
        } catch (e) { /* ignore */ }
      });
    });
  }

  function openTemplateDialog() {
    const wrap = document.createElement('div');
    wrap.className = 'overlay';
    wrap.innerHTML = '<div class="dialog"><h3>New template</h3>' +
      '<label class="field"><span>Name</span><input id="template-name" maxlength="80" placeholder="For example: Slow burn rules"></label>' +
      '<label class="field"><span>Text</span><textarea id="template-text" rows="6" placeholder="Rules or facts to add to a chat"></textarea></label>' +
      '<div class="error" id="template-err" style="display:none"></div>' +
      '<div class="dialog-actions"><button class="link" data-x="cancel">Cancel</button>' +
      '<button class="link" data-x="ok">Save</button></div></div>';
    document.body.appendChild(wrap);
    const textArea = wrap.querySelector('#template-text');
    attachPickers(textArea);
    wrap.addEventListener('click', async function (e) {
      if (e.target === wrap || e.target.dataset.x === 'cancel') wrap.remove();
      if (e.target.dataset.x === 'ok') {
        const name = wrap.querySelector('#template-name').value.trim();
        const text = textArea.value.trim();
        const errBox = wrap.querySelector('#template-err');
        if (!name || !text) {
          errBox.textContent = 'Name and text are required.';
          errBox.style.display = 'block';
          return;
        }
        try {
          await api('/api/v1/templates', { method: 'POST', body: { name: name, text: text } });
          wrap.remove();
          mountProfile();
        } catch (err) {
          errBox.textContent = err.message;
          errBox.style.display = 'block';
        }
      }
    });
  }

  async function exportJson() {
    const errBox = app.querySelector('#export-err');
    if (errBox) errBox.style.display = 'none';
    try {
      const res = await fetch(baseUrl.replace(/\/$/, '') + '/api/v1/export', { credentials: 'include' });
      if (!res.ok) throw new Error('Export failed (' + res.status + ').');
      const blob = await res.blob();
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = 'vespera-export.json';
      document.body.appendChild(a);
      a.click();
      a.remove();
      setTimeout(function () { URL.revokeObjectURL(url); }, 5000);
    } catch (e) {
      if (errBox) {
        errBox.textContent = e.message;
        errBox.style.display = 'block';
      }
    }
  }

  function bindPersonaList(personas) {
    app.querySelectorAll('[data-persona]').forEach(function (row) {
      row.addEventListener('click', function () {
        const p = personas.find(function (x) { return x.id === row.dataset.persona; });
        if (p) openPersona(p);
      });
    });
  }

  /* ---------- character screen ---------- */
  function openCharacter(character) {
    if (!character) return;
    state.currentCharacter = character;
    state.view = 'character';
    render();
  }

  function renderCharacter() {
    const c = state.currentCharacter;
    app.innerHTML =
      '<div class="screen">' +
      '<div class="topbar">' +
      '<button class="icon-btn" id="char-back" title="Back">' + svg('back') + '</button>' +
      '<div class="topbar-title">' + fmt(c.name || 'Character') + '</div>' +
      '<button class="icon-btn" id="char-share" title="Share character">' + svg('share') + '</button>' +
      '<button class="icon-btn" id="char-delete" title="Delete character">' + svg('trash') + '</button>' +
      '</div>' +
      '<div class="scroll-area">' +
      '<div class="card char-card">' + avatarHtml(c, 84) +
      '<div style="min-width:0"><div class="name">' + fmt(c.name || 'Unnamed') + '</div>' +
      (c.description ? '<div class="desc">' + fmt(c.description) + '</div>' : '') + '</div></div>' +
      '<div class="char-actions"><button class="btn" id="start-chat">+ Start new chat</button></div>' +
      '<div class="error" id="char-err" style="display:none;padding:8px 16px 0"></div>' +
      '<div id="char-chats" style="padding:14px 16px 0">' + spinner() + '</div>' +
      '</div></div>';
    hydrateAvatars(app);

    app.querySelector('#char-back').addEventListener('click', function () {
      state.tab = 'discover';
      state.view = 'tabs';
      render();
    });
    app.querySelector('#char-delete').addEventListener('click', function () {
      confirmDialog('Delete character?', 'This removes ' + (c.name || 'the character') + ' and its image. Chats stay on the server until removed.', 'Delete', async function () {
        try {
          await api('/api/v1/characters/' + encodeURIComponent(c.id), { method: 'DELETE' });
          state.characters = state.characters.filter(function (x) { return x.id !== c.id; });
          imgUrls.delete(c.id);
          state.view = 'tabs';
          render();
        } catch (e) {
          showCharError(e.message);
        }
      });
    });
    app.querySelector('#char-share').addEventListener('click', async function () {
      try {
        const link = await api('/api/v1/characters/' + encodeURIComponent(c.id) + '/share', { method: 'POST' });
        const url = link.url || ('https://vespera.mzcy.dev/app/?share=' + encodeURIComponent(link.token));
        const wrap = document.createElement('div');
        wrap.className = 'overlay';
        wrap.innerHTML = '<div class="dialog"><h3>Share character</h3>' +
          '<p>Anyone with this link can view and import a copy of ' + esc(c.name || 'this character') + '.</p>' +
          '<input id="share-url" readonly value="' + esc(url) + '" style="width:100%;background:var(--surface-2);border:1px solid var(--line);border-radius:10px;padding:10px;color:var(--text)">' +
          '<div class="dialog-actions"><button class="link" data-x="cancel">Close</button>' +
          '<button class="link" data-x="copy">Copy link</button></div></div>';
        document.body.appendChild(wrap);
        wrap.addEventListener('click', function (e) {
          if (e.target === wrap || e.target.dataset.x === 'cancel') wrap.remove();
          if (e.target.dataset.x === 'copy') {
            const input = wrap.querySelector('#share-url');
            input.select();
            if (navigator.clipboard && navigator.clipboard.writeText) {
              navigator.clipboard.writeText(url).catch(function () { document.execCommand('copy'); });
            } else {
              document.execCommand('copy');
            }
            e.target.textContent = 'Copied';
          }
        });
      } catch (e) {
        showCharError(e.message);
      }
    });
    app.querySelector('#start-chat').addEventListener('click', startChat);
    loadCharacterChats(c);
  }

  function showCharError(msg) {
    const el = app.querySelector('#char-err');
    if (!el) return;
    el.textContent = msg;
    el.style.display = 'block';
  }

  async function loadCharacterChats(c) {
    const box = app.querySelector('#char-chats');
    if (!box) return;
    try {
      const chats = await api('/api/v1/chats?characterId=' + encodeURIComponent(c.id));
      chats.sort(function (a, b) {
        return String(b.updatedAt || b.createdAt || '').localeCompare(String(a.updatedAt || a.createdAt || ''));
      });
      if (!chats.length) {
        box.innerHTML = '<div class="none" style="padding:20px 0">No chats yet. Tap Start new chat.</div>';
        return;
      }
      box.innerHTML = chats.map(function (ch) {
        return '<div class="chat-row" data-open-chat="' + esc(ch.id) + '" style="margin-bottom:10px">' +
          '<div class="grow"><div class="t">' + fmt((ch.title && ch.title.trim()) || (c.name || 'Chat')) + '</div>' +
          '<div class="s">' + fmt((ch.authorNote && ch.authorNote.trim()) || 'Tap to open') + '</div></div>' +
          '<button class="icon-btn" data-delete-chat="' + esc(ch.id) + '" title="Delete chat">' + svg('trash') + '</button></div>';
      }).join('');
      box.querySelectorAll('[data-open-chat]').forEach(function (row) {
        row.addEventListener('click', function () {
          const ch = chats.find(function (x) { return x.id === row.dataset.openChat; });
          if (ch) openChat(c, ch);
        });
      });
      box.querySelectorAll('[data-delete-chat]').forEach(function (btn) {
        btn.addEventListener('click', function (e) {
          e.stopPropagation();
          const id = btn.dataset.deleteChat;
          confirmDialog('Delete chat?', 'This removes the chat and all its messages.', 'Delete', async function () {
            try {
              await api('/api/v1/chats/' + encodeURIComponent(id), { method: 'DELETE' });
              loadCharacterChats(c);
            } catch (err) {
              showCharError(err.message);
            }
          });
        });
      });
    } catch (e) {
      box.innerHTML = '<div class="error">' + esc(e.message) + '</div>';
    }
  }

  async function startChat() {
    const c = state.currentCharacter;
    if (!c || state.busy) return;
    const btn = app.querySelector('#start-chat');
    btn.disabled = true;
    btn.textContent = 'Starting...';
    try {
      let personas = await api('/api/v1/personas');
      if (!personas.length) {
        personas = [await api('/api/v1/personas', { method: 'POST', body: { name: 'User' } })];
      }
      const persona = personas.find(function (p) { return p.isDefault; }) || personas[0];
      const chat = await api('/api/v1/chats', {
        method: 'POST',
        body: { characterId: c.id, personaId: persona.id, title: '' },
      });
      openChat(c, chat);
    } catch (e) {
      showCharError(e.message);
      btn.disabled = false;
      btn.textContent = '+ Start new chat';
    }
  }

  /* ---------- chat screen ---------- */
  function openChat(character, chat) {
    state.currentCharacter = character;
    state.currentChat = chat;
    state.messages = [];
    state.chatError = null;
    state.view = 'chat';
    render();
  }

  function renderChat() {
    const title = (state.currentChat && state.currentChat.title && state.currentChat.title.trim()) ||
      (state.currentCharacter && state.currentCharacter.name) || 'Chat';
    app.innerHTML =
      '<div class="chat-screen">' +
      '<div class="topbar">' +
      '<button class="icon-btn" id="chat-back" title="Back">' + svg('back') + '</button>' +
      '<div class="topbar-title">' + fmt(title) + '</div>' +
      '<button class="icon-btn" id="chat-note" title="Author note">' + svg('edit') + '</button>' +
      '</div>' +
      '<div class="chat-error" id="chat-err" style="display:none"></div>' +
      '<div class="messages" id="messages">' + spinner() + '</div>' +
      '<div class="composer">' +
      '<div class="composer-main"><textarea id="chat-input" rows="1" placeholder="Message..."></textarea></div>' +
      '<button class="send-btn" id="chat-send" title="Send">' + svg('send') + '</button>' +
      '</div></div>';

    app.querySelector('#chat-back').addEventListener('click', function () {
      state.view = 'character';
      state.currentChat = null;
      render();
    });
    app.querySelector('#chat-note').addEventListener('click', function () {
      const chat = state.currentChat;
      chatNotesDialog(chat, async function (values) {
        try {
          const updated = await api('/api/v1/chats/' + encodeURIComponent(chat.id), {
            method: 'PATCH',
            body: { authorNote: values.authorNote, worldInfo: values.worldInfo },
          });
          state.currentChat = updated;
        } catch (e) {
          showChatError(e.message);
        }
      });
    });

    const input = app.querySelector('#chat-input');
    attachPickers(input);
    const sendBtn = app.querySelector('#chat-send');
    function autoGrow() {
      input.style.height = 'auto';
      input.style.height = Math.min(input.scrollHeight, 120) + 'px';
    }
    input.addEventListener('input', autoGrow);
    input.addEventListener('keydown', function (e) {
      if (e.key === 'Enter' && !e.shiftKey) {
        e.preventDefault();
        sendMessage();
      }
    });
    sendBtn.addEventListener('click', sendMessage);

    loadMessages(true);
  }

  function showChatError(msg) {
    const el = app.querySelector('#chat-err');
    if (!el) return;
    el.textContent = msg || '';
    el.style.display = msg ? 'block' : 'none';
  }

  async function loadMessages(showSpinner) {
    const chat = state.currentChat;
    if (!chat) return;
    const box = app.querySelector('#messages');
    if (!box) return;
    if (showSpinner) box.innerHTML = spinner();
    try {
      state.messages = await api('/api/v1/chats/' + encodeURIComponent(chat.id) + '/messages');
      paintMessages();
    } catch (e) {
      showChatError(e.message);
      if (showSpinner) box.innerHTML = '<div class="error" style="text-align:center">' + esc(e.message) + '</div>';
    }
  }

  function activeText(m) {
    const s = m.swipes || [];
    if (!s.length) return '';
    const i = Math.min(Math.max(m.activeSwipeIndex || 0, 0), s.length - 1);
    return s[i] || '';
  }

  function activePath(all) {
    if (!all || !all.length) return [];
    const byId = {};
    all.forEach(function (m) { if (m.id) byId[m.id] = m; });
    const parentIds = {};
    all.forEach(function (m) { if (m.parentId) parentIds[m.parentId] = true; });
    let current = null;
    for (let i = all.length - 1; i >= 0; i--) {
      if (all[i].id && !parentIds[all[i].id]) { current = all[i]; break; }
    }
    if (!current) current = all[all.length - 1];
    const path = [];
    const seen = {};
    while (current && !seen[String(current.id)]) {
      seen[String(current.id)] = true;
      path.unshift(current);
      current = current.parentId ? byId[current.parentId] : null;
    }
    return path;
  }

  function paintMessages() {
    const box = app.querySelector('#messages');
    if (!box) return;
    const chat = state.currentChat;
    const path = activePath(state.messages);
    const busy = state.busy;
    if (!path.length && !busy) {
      box.innerHTML = emptyHint('No messages yet', 'Write the first message.');
      return;
    }
    let html = '';
    path.forEach(function (m, index) {
      const role = m.role || 'assistant';
      const text = activeText(m);
      if (role === 'system') {
        html += '<div class="sys">' + fmt(text) + '</div>';
        return;
      }
      const isUser = role === 'user';
      const canSwipe = index === path.length - 1 && role === 'assistant' && !busy && m.id && m.parentId != null;
      const canImagine = !!m.id && !busy && !state.generatingImageId;
      const imagining = state.generatingImageId === m.id;
      const imgHtml = m.imageUrl
        ? '<div class="msg-image"><img data-msg-image="' + esc(m.imageUrl) + '" alt="Generated image"></div>'
        : '';
      const imagineBtn = m.id
        ? '<button class="swipe-btn" data-imagine="' + esc(m.id) + '"' + (imagining || !canImagine ? ' disabled' : '') + '>' +
          svg('sparkles') + (imagining ? ' Creating...' : (m.imageUrl ? ' New image (beta)' : ' Imagine (beta)')) + '</button>'
        : '';
      const actions = imagineBtn + (canSwipe ? '<button class="swipe-btn" data-swipe="' + esc(m.id) + '">' + svg('refresh') + ' Swipe</button>' : '');
      html += '<div class="msg ' + (isUser ? 'user' : 'assistant') + '">' +
        '<div class="bubble">' + fmt(text) + '</div>' + imgHtml +
        (actions ? '<div class="msg-actions">' + actions + '</div>' : '') +
        '</div>';
    });
    if (state.pendingUser != null) {
      html += '<div class="msg user"><div class="bubble">' + fmt(state.pendingUser) + '</div></div>';
    }
    if (state.streamText != null) {
      html += '<div class="msg assistant" id="streaming-bubble"><div class="bubble">' + fmt(state.streamText || '...') + '</div></div>';
    }
    box.innerHTML = html;
    box.querySelectorAll('[data-swipe]').forEach(function (btn) {
      btn.addEventListener('click', function () { swipeMessage(btn.dataset.swipe); });
    });
    box.querySelectorAll('[data-imagine]').forEach(function (btn) {
      btn.addEventListener('click', function () { imagineMessage(btn.dataset.imagine); });
    });
    hydrateMessageImages(box);
    box.scrollTop = box.scrollHeight;
    updateSendState();
  }

  function hydrateMessageImages(root) {
    const nodes = Array.prototype.slice.call(root.querySelectorAll('img[data-msg-image]'));
    nodes.forEach(function (img) {
      const path = img.dataset.msgImage;
      fetch(baseUrl.replace(/\/$/, '') + path, { credentials: 'include' })
        .then(function (res) {
          if (!res.ok) throw new Error('no image');
          return res.blob();
        })
        .then(function (blob) { img.src = URL.createObjectURL(blob); })
        .catch(function () { if (img.parentNode) img.parentNode.style.display = 'none'; });
    });
  }

  async function imagineMessage(messageId) {
    if (state.generatingImageId) return;
    showChatError('');
    state.generatingImageId = messageId;
    paintMessages();
    try {
      const updated = await api('/api/v1/messages/' + encodeURIComponent(messageId) + '/image', { method: 'POST' });
      state.messages = state.messages.map(function (m) { return m.id === updated.id ? updated : m; });
    } catch (e) {
      showChatError(e.message);
    } finally {
      state.generatingImageId = null;
      paintMessages();
    }
  }

  function updateStreamingBubble() {
    const bubble = app.querySelector('#streaming-bubble .bubble');
    if (bubble) bubble.innerHTML = fmt(state.streamText || '...');
    const box = app.querySelector('#messages');
    if (box) box.scrollTop = box.scrollHeight;
  }

  function updateSendState() {
    const input = app.querySelector('#chat-input');
    const btn = app.querySelector('#chat-send');
    if (input) input.disabled = state.busy;
    if (btn) btn.disabled = state.busy || !input || !input.value.trim();
  }

  async function sendMessage() {
    const input = app.querySelector('#chat-input');
    const chat = state.currentChat;
    if (!input || !chat) return;
    const text = input.value.trim();
    if (!text || state.busy) return;
    input.value = '';
    input.style.height = 'auto';
    showChatError('');
    state.busy = true;
    state.pendingUser = text;
    state.streamText = '';
    paintMessages();
    try {
      await stream('/api/v1/chats/' + encodeURIComponent(chat.id) + '/reply', { content: text }, function (delta) {
        state.streamText = (state.streamText || '') + delta;
        updateStreamingBubble();
      });
      state.pendingUser = null;
      state.streamText = null;
      await loadMessages(false);
    } catch (e) {
      showChatError(e.message);
      state.pendingUser = null;
      state.streamText = null;
      try {
        state.messages = await api('/api/v1/chats/' + encodeURIComponent(chat.id) + '/messages');
      } catch (err) { /* ignore */ }
    } finally {
      state.busy = false;
      state.pendingUser = null;
      state.streamText = null;
      paintMessages();
    }
  }

  async function swipeMessage(messageId) {
    if (state.busy || !state.currentChat) return;
    const chat = state.currentChat;
    showChatError('');
    state.busy = true;
    state.streamText = '';
    paintMessages();
    try {
      await stream('/api/v1/messages/' + encodeURIComponent(messageId) + '/swipes', undefined, function (delta) {
        state.streamText = (state.streamText || '') + delta;
        updateStreamingBubble();
      });
      state.streamText = null;
      await loadMessages(false);
    } catch (e) {
      showChatError(e.message);
      state.streamText = null;
    } finally {
      state.busy = false;
      state.streamText = null;
      paintMessages();
    }
  }

  function chatNotesDialog(chat, onSave) {
    const wrap = document.createElement('div');
    wrap.className = 'overlay';
    wrap.innerHTML = '<div class="dialog"><h3>Chat notes</h3>' +
      '<p>Author note guides the tone. Leave empty to use the character default.</p>' +
      '<label class="field"><span>Author note</span><textarea id="note-text">' + esc((chat && chat.authorNote) || '') + '</textarea></label>' +
      '<p>World info and rules: facts and rules the character always remembers in this chat.</p>' +
      '<label class="field"><span>World info</span><textarea id="world-text">' + esc((chat && chat.worldInfo) || '') + '</textarea></label>' +
      '<div id="note-templates"></div>' +
      '<div class="dialog-actions"><button class="link" data-x="cancel">Cancel</button>' +
      '<button class="link" data-x="ok">Save</button></div></div>';
    document.body.appendChild(wrap);
    const noteArea = wrap.querySelector('#note-text');
    const worldArea = wrap.querySelector('#world-text');
    attachPickers(noteArea);
    attachPickers(worldArea);
    api('/api/v1/templates').then(function (templates) {
      const holder = wrap.querySelector('#note-templates');
      if (!holder) return;
      if (!templates || !templates.length) return;
      holder.innerHTML = '<div class="label" style="text-align:left">Templates (tap to add to world info)</div>' +
        '<div class="chips">' + templates.map(function (t, i) {
          return '<button class="chip" type="button" data-note-template="' + i + '">+ ' + esc(t.name || 'Template') + '</button>';
        }).join('') + '</div>';
      holder.querySelectorAll('[data-note-template]').forEach(function (btn) {
        btn.addEventListener('click', function () {
          const t = templates[Number(btn.dataset.noteTemplate)];
          if (!t || !t.text) return;
          worldArea.value = worldArea.value.trim() ? worldArea.value.replace(/\s+$/, '') + '\n' + t.text : t.text;
        });
      });
    }).catch(function () { /* templates are optional */ });
    wrap.addEventListener('click', function (e) {
      if (e.target === wrap || e.target.dataset.x === 'cancel') wrap.remove();
      if (e.target.dataset.x === 'ok') {
        const values = { authorNote: noteArea.value, worldInfo: worldArea.value };
        wrap.remove();
        onSave(values);
      }
    });
  }

  function openImportDialog(token) {
    const wrap = document.createElement('div');
    wrap.className = 'overlay';
    wrap.innerHTML = '<div class="dialog"><h3>Import character</h3>' +
      '<p>Paste a Vespera share link or token.</p>' +
      '<input id="import-token" value="' + esc(token || '') + '" placeholder="Share link or token" style="width:100%;background:var(--surface-2);border:1px solid var(--line);border-radius:10px;padding:10px;color:var(--text)">' +
      '<div class="error" id="import-err" style="display:none"></div>' +
      '<div class="dialog-actions"><button class="link" data-x="cancel">Cancel</button>' +
      '<button class="link" data-x="ok">Import</button></div></div>';
    document.body.appendChild(wrap);
    wrap.addEventListener('click', async function (e) {
      if (e.target === wrap || e.target.dataset.x === 'cancel') wrap.remove();
      if (e.target.dataset.x === 'ok') {
        const raw = wrap.querySelector('#import-token').value.trim();
        const tok = raw.indexOf('share=') >= 0 ? raw.split('share=')[1].split('&')[0].split('#')[0] : raw;
        const errBox = wrap.querySelector('#import-err');
        if (!tok) {
          errBox.textContent = 'Paste a share link or token.';
          errBox.style.display = 'block';
          return;
        }
        try {
          const created = await api('/api/v1/characters/import', { method: 'POST', body: { token: tok } });
          state.characters.push(created);
          wrap.remove();
          openCharacter(created);
        } catch (err) {
          errBox.textContent = err.message;
          errBox.style.display = 'block';
        }
      }
    });
  }

  function maybeOpenSharedLink() {
    try {
      const params = new URLSearchParams(window.location.search);
      const token = params.get('share');
      if (!token) return;
      window.history.replaceState({}, '', window.location.pathname);
      openImportDialog(token);
    } catch (e) { /* ignore */ }
  }

  /* ---------- persona editor ---------- */
  function openPersona(persona) {
    state.editingPersona = persona || null;
    state.view = 'persona';
    render();
  }

  const MAX_DESC = 625;
  const PERSONA_CHIPS = [
    { label: 'Gender', template: 'Gender: ' },
    { label: 'Appearance', template: 'Eyes: \nHair: \nSkin: \nClothing: ' },
    { label: 'Species', template: 'Species: ' },
    { label: 'Backstory', template: 'Backstory: ' },
  ];

  function renderPersona() {
    const p = state.editingPersona;
    const name = p && p.name ? p.name : '';
    const desc = p && p.description ? p.description : '';
    const isDefault = !!(p && p.isDefault);
    app.innerHTML =
      '<div class="screen">' +
      '<div class="topbar">' +
      '<button class="icon-btn" id="persona-back" title="Back">' + svg('back') + '</button>' +
      '<div class="topbar-title">Edit Persona</div>' +
      (p && p.id ? '<button class="icon-btn" id="persona-delete" title="Delete persona">' + svg('trash') + '</button>' : '<div class="spacer"></div>') +
      '</div>' +
      '<div class="scroll-area"><div class="persona-scroll">' +
      '<div class="persona-avatar" id="persona-initial">' + esc((name.trim() || 'P').slice(0, 1).toUpperCase()) + '</div>' +
      '<div class="label">My Name</div>' +
      '<input id="p-name" class="field" style="width:100%;background:var(--surface);border:1px solid var(--line);border-radius:14px;padding:13px 14px;outline:none" value="' + esc(name) + '">' +
      '<div class="label">My Description</div>' +
      '<textarea id="p-desc" rows="9" style="width:100%;background:var(--surface);border:1px solid var(--line);border-radius:14px;padding:13px 14px;outline:none;resize:vertical">' + esc(desc) + '</textarea>' +
      '<div class="counter" id="p-count">' + desc.length + '/' + MAX_DESC + '</div>' +
      '<div class="chips">' + PERSONA_CHIPS.map(function (c, i) {
        return '<button class="chip" type="button" data-chip="' + i + '">+ ' + esc(c.label) + '</button>';
      }).join('') + '</div>' +
      '<div class="switch-row"><span>Set as Default</span>' +
      '<label class="switch"><input type="checkbox" id="p-default"' + (isDefault ? ' checked' : '') + '><span></span></label></div>' +
      '<div class="error" id="p-err" style="display:none"></div>' +
      '<button class="btn" id="p-save" style="margin-top:18px">Save</button>' +
      '</div></div></div>';

    const nameInput = app.querySelector('#p-name');
    const descInput = app.querySelector('#p-desc');
    attachPickers(descInput);
    const count = app.querySelector('#p-count');
    const initial = app.querySelector('#persona-initial');
    const errBox = app.querySelector('#p-err');

    app.querySelector('#persona-back').addEventListener('click', function () {
      state.view = 'tabs';
      state.tab = 'profile';
      render();
    });
    const del = app.querySelector('#persona-delete');
    if (del) {
      del.addEventListener('click', function () {
        confirmDialog('Delete persona?', 'This removes ' + ((p && p.name) || 'the persona') + '. Chats that use it stay on the server.', 'Delete', async function () {
          try {
            await api('/api/v1/personas/' + encodeURIComponent(p.id), { method: 'DELETE' });
            state.view = 'tabs';
            state.tab = 'profile';
            render();
          } catch (e) {
            showErr(e.message);
          }
        });
      });
    }
    function showErr(msg) {
      errBox.textContent = msg || '';
      errBox.style.display = msg ? 'block' : 'none';
    }
    nameInput.addEventListener('input', function () {
      initial.textContent = (nameInput.value.trim() || 'P').slice(0, 1).toUpperCase();
    });
    descInput.addEventListener('input', function () {
      if (descInput.value.length > MAX_DESC) descInput.value = descInput.value.slice(0, MAX_DESC);
      count.textContent = descInput.value.length + '/' + MAX_DESC;
    });
    app.querySelectorAll('[data-chip]').forEach(function (btn) {
      btn.addEventListener('click', function () {
        const chip = PERSONA_CHIPS[Number(btn.dataset.chip)];
        const key = chip.template.split(':')[0] + ':';
        if (descInput.value.toLowerCase().indexOf(key.toLowerCase()) >= 0) return;
        const prefix = descInput.value === '' || /\n$/.test(descInput.value) ? '' : '\n';
        let next = descInput.value + prefix + chip.template;
        if (next.length > MAX_DESC) next = next.slice(0, MAX_DESC);
        descInput.value = next;
        count.textContent = descInput.value.length + '/' + MAX_DESC;
      });
    });
    app.querySelector('#p-save').addEventListener('click', async function () {
      const btn = app.querySelector('#p-save');
      const req = {
        name: nameInput.value.trim(),
        description: descInput.value.trim(),
        isDefault: app.querySelector('#p-default').checked,
      };
      if (!req.name) return showErr('Enter a name.');
      btn.disabled = true;
      btn.textContent = 'Saving...';
      try {
        if (p && p.id) {
          await api('/api/v1/personas/' + encodeURIComponent(p.id), { method: 'PUT', body: req });
        } else {
          await api('/api/v1/personas', { method: 'POST', body: req });
        }
        state.view = 'tabs';
        state.tab = 'profile';
        render();
      } catch (e) {
        showErr(e.message);
        btn.disabled = false;
        btn.textContent = 'Save';
      }
    });
  }

  /* ---------- router ---------- */
  function render() {
    if (state.view === 'login') {
      renderLogin();
      return;
    }
    if (state.view === 'tabs') return renderTabs();
    if (state.view === 'character') return renderCharacter();
    if (state.view === 'chat') return renderChat();
    if (state.view === 'persona') return renderPersona();
    state.view = 'tabs';
    renderTabs();
  }

  async function boot() {
    app.innerHTML = spinner();
    try {
      const me = await api('/api/v1/auth/me');
      username = me.username || username;
      if (username) localStorage.setItem(LS.user, username);
      state.view = 'tabs';
      state.tab = 'discover';
      try { await loadCharacters(); } catch (e) { /* tabs will show the error */ }
      render();
      maybeOpenSharedLink();
    } catch (e) {
      state.view = 'login';
      renderLogin();
    }
  }

  boot();
})();
