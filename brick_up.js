const API_TOKEN = document.querySelector('meta[name="inblock-token"]')?.content || '';
const STORAGE_KEY = 'brick-up-prototype-v1';
const ONBOARDING_KEY = 'brick-up-onboarding-v1';
const DEFAULT_SETTINGS = {
  bedtime: '22:30',
  wakeTime: '06:00',
  radius: 3,
  beaconId: null,
  referenceRssi: -59,
  referenceCalibrationRadius: null,
  days: ['1', '2', '3', '4', '5', '6', '0'],
  bedtimeSimulated: false
};
const state = {
  apps: [],
  websites: [],
  presets: [],
  processes: [],
  installedApps: [],
  source: 'preset',
  sessionStatus: 'idle',
  remainingSeconds: 0,
  settings: { ...DEFAULT_SETTINGS },
  ble: {
    scanning: false,
    error: null,
    devices: [],
    selected_id: null,
    selected_name: null,
    radius: DEFAULT_SETTINGS.radius,
    reference_rssi: DEFAULT_SETTINGS.referenceRssi,
    rssi: null,
    distance_m: null,
    outside: null,
    signal_lost: false
  },
  managerTab: 'apps',
  syncingSimulation: false
};

const elements = {
  overallStatus: document.getElementById('overallStatus'),
  bedtimeDisplay: document.getElementById('bedtimeDisplay'),
  wakeDisplay: document.getElementById('wakeDisplay'),
  durationLabel: document.getElementById('durationLabel'),
  appList: document.getElementById('appList'),
  managedApps: document.getElementById('managedApps'),
  managedWebsites: document.getElementById('managedWebsites'),
  appChoices: document.getElementById('appChoices'),
  choiceSearch: document.getElementById('choiceSearch'),
  appLockMessage: document.getElementById('appLockMessage'),
  manager: document.getElementById('blocklistDialog'),
  managerNotice: document.getElementById('managerNotice'),
  scenarioNotice: document.getElementById('scenarioNotice'),
  modeStatus: document.getElementById('modeStatus'),
  simulateBedtimeBtn: document.getElementById('simulateBedtimeBtn'),
  checkUpdatesBtn: document.getElementById('checkUpdatesBtn'),
  updateStatus: document.getElementById('updateStatus'),
  settingsNotice: document.getElementById('settingsNotice'),
  blockOverlay: document.getElementById('blockOverlay')
};

const views = {
  home: document.getElementById('viewHome'),
  schedule: document.getElementById('viewSchedule'),
  blocks: document.getElementById('viewBlocks')
};
const navButtons = {
  home: document.getElementById('homeNav'),
  schedule: document.getElementById('scheduleNav'),
  blocks: document.getElementById('appsNav')
};
let currentView = 'home';

function setView(name) {
  if (!views[name]) return;
  currentView = name;
  Object.entries(views).forEach(([key, view]) => {
    view.hidden = key !== name;
  });
  Object.entries(navButtons).forEach(([key, button]) => {
    button.classList.toggle('selected', key === name);
    if (key === name) {
      button.setAttribute('aria-current', 'page');
    } else {
      button.removeAttribute('aria-current');
    }
  });
  window.scrollTo({ top: 0 });
}

const onboardingSteps = [
  {
    eyebrow: 'Selamat datang di Brick Up',
    title: 'Bangun dinding.<br />Istirahatkan pikiranmu.',
    copy: 'Taruh Brick jauh dari tempat tidur. Ponselmu kembali dekat dengannya saat waktu istirahat ingin ditutup.'
  },
  {
    eyebrow: '1. Atur jam istirahat',
    title: 'Pilih waktu tidur.<br />Pilih waktu bangun.',
    copy: 'Tetapkan jadwal harian agar Brick Mode hanya aktif pada jendela istirahat yang kamu pilih.'
  },
  {
    eyebrow: '2. Pilih gangguan',
    title: 'Batasi aplikasi<br />yang menghabiskan waktu.',
    copy: 'Pilih aplikasi dan situs yang harus berhenti saat kamu berada di dalam radius Brick.'
  },
  {
    eyebrow: '3. Siapkan beacon',
    title: 'Pasang Brick<br />di luar jangkauan tempat tidur.',
    copy: 'Siarkan beacon dari ESP32-C3, lalu pindai dan pilih beacon BLE di dashboard Brick Up.'
  },
  {
    eyebrow: 'Semua siap',
    title: 'Brick Up menjaga<br />saat kamu beristirahat.',
    copy: 'Aktifkan jam tidur; Brick Mode berjalan saat beacon BLE berada di dalam radius.'
  }
];
let onboardingIndex = 0;

function escapeHtml(value) {
  return String(value).replace(/[&<>"']/g, (character) => ({
    '&': '&amp;',
    '<': '&lt;',
    '>': '&gt;',
    '"': '&quot;',
    "'": '&#39;'
  })[character]);
}

async function api(path, options = {}) {
  const headers = new Headers(options.headers || {});
  if (options.method && options.method !== 'GET') {
    headers.set('X-InBlock-Token', API_TOKEN);
    headers.set('Content-Type', 'application/json');
  }
  const response = await fetch(path, { ...options, headers });
  let payload = {};
  if (response.status !== 204) {
    const body = await response.text();
    if (body) {
      try {
        payload = JSON.parse(body);
      } catch {
        throw new Error(
          `Agent mengembalikan respons non-JSON (HTTP ${response.status}: ${body.slice(0, 100)}). ` +
          'Jalankan agent InBlock dan buka aplikasi melalui http://127.0.0.1:8765.'
        );
      }
    }
  }
  if (!response.ok) {
    throw new Error(payload.error || `Permintaan gagal (${response.status}).`);
  }
  return payload;
}

function loadSettings() {
  try {
    const saved = JSON.parse(localStorage.getItem(STORAGE_KEY) || '{}');
    const radius = Number(saved.radius);
    const referenceRssi = Number(saved.referenceRssi);
    const calibrationRadius = Number(saved.referenceCalibrationRadius);
    const hasBoundaryCalibration = Number.isInteger(calibrationRadius)
      && calibrationRadius >= 2
      && calibrationRadius <= 5
      && Number.isInteger(referenceRssi)
      && referenceRssi >= -100
      && referenceRssi <= -20;
    state.settings = {
      bedtime: typeof saved.bedtime === 'string' ? saved.bedtime : DEFAULT_SETTINGS.bedtime,
      wakeTime: typeof saved.wakeTime === 'string' ? saved.wakeTime : DEFAULT_SETTINGS.wakeTime,
      radius: Number.isInteger(radius) && radius >= 2 && radius <= 5 ? radius : DEFAULT_SETTINGS.radius,
      beaconId: typeof saved.beaconId === 'string' ? saved.beaconId : null,
      referenceRssi: hasBoundaryCalibration
        ? referenceRssi
        : DEFAULT_SETTINGS.referenceRssi,
      referenceCalibrationRadius: hasBoundaryCalibration
        ? calibrationRadius
        : DEFAULT_SETTINGS.referenceCalibrationRadius,
      days: Array.isArray(saved.days) && saved.days.length
        ? saved.days.filter((day) => /^\d$/.test(day))
        : [...DEFAULT_SETTINGS.days],
      bedtimeSimulated: saved.bedtimeSimulated === true
    };
    if (!/^\d{2}:\d{2}$/.test(state.settings.bedtime)) state.settings.bedtime = DEFAULT_SETTINGS.bedtime;
    if (!/^\d{2}:\d{2}$/.test(state.settings.wakeTime)) state.settings.wakeTime = DEFAULT_SETTINGS.wakeTime;
  } catch (error) {
    console.error('Pengaturan Brick Up lokal tidak dapat dibaca:', error);
    localStorage.removeItem(STORAGE_KEY);
  }
}

function saveSettings() {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(state.settings));
  } catch (error) {
    console.error('Pengaturan Brick Up tidak dapat disimpan:', error);
    elements.scenarioNotice.textContent = 'Pengaturan tidak dapat disimpan di perangkat ini.';
  }
}

function parseClock(value) {
  const [hours, minutes] = value.split(':').map(Number);
  return hours * 60 + minutes;
}

function getSleepDurationMinutes() {
  const start = parseClock(state.settings.bedtime);
  const end = parseClock(state.settings.wakeTime);
  return (end - start + 1440) % 1440 || 1440;
}

function formatDuration(minutes) {
  const hours = Math.floor(minutes / 60);
  const remainder = minutes % 60;
  if (!hours) return `${remainder} menit`;
  if (!remainder) return `${hours} jam`;
  return `${hours} jam ${remainder} menit`;
}

function formatTime(seconds) {
  const hours = Math.floor(seconds / 3600).toString().padStart(2, '0');
  const minutes = Math.floor((seconds % 3600) / 60).toString().padStart(2, '0');
  return `${hours}:${minutes}`;
}

function getActiveApps() {
  return state.apps.filter((app) => app.enabled);
}

function isSessionLocked() {
  return ['active', 'quiz', 'review'].includes(state.sessionStatus);
}

function renderAppList() {
  const apps = getActiveApps();
  const entries = [
    ...apps.map((app) => ({ name: app.name, kind: 'app' })),
    ...state.websites.map((site) => ({ name: site.domain, kind: 'site' }))
  ];
  elements.appList.replaceChildren();
  if (!entries.length) {
    const empty = document.createElement('p');
    empty.className = 'muted-inline';
    empty.textContent = 'Belum ada aplikasi atau situs di daftar blokir.';
    elements.appList.appendChild(empty);
    return;
  }
  entries.slice(0, 8).forEach((entry) => {
    const chip = document.createElement('span');
    chip.className = 'app-option';
    chip.innerHTML = `<span class="app-dot${entry.kind === 'site' ? ' site-dot' : ''}"></span><span>${escapeHtml(entry.name)}</span>`;
    elements.appList.appendChild(chip);
  });
}

function renderManagedApps() {
  const locked = isSessionLocked();
  elements.managedApps.replaceChildren();
  elements.appLockMessage.textContent = locked
    ? 'Daftar terkunci selama Brick Mode. Aplikasi baru tetap dapat ditambahkan.'
    : 'Aplikasi terpilih akan diblokir selama Brick Mode.';

  state.apps.forEach((app) => {
    const row = document.createElement('div');
    row.className = 'managed-row';
    const checkboxId = `app-enabled-${app.id}`;
    row.innerHTML = `
      <label class="managed-app" for="${escapeHtml(checkboxId)}">
        <input id="${escapeHtml(checkboxId)}" type="checkbox" ${app.enabled ? 'checked' : ''} ${locked ? 'disabled' : ''} />
        <span><strong>${escapeHtml(app.name)}</strong><small>${escapeHtml(app.process_names.join(', ') || app.exe_path || 'Aplikasi Windows')}</small></span>
      </label>
      <button class="remove-btn" type="button" data-remove-app="${escapeHtml(app.id)}" ${locked ? 'disabled title="Daftar terkunci selama Brick Mode"' : ''}>Hapus</button>
    `;
    elements.managedApps.appendChild(row);
    row.querySelector('input').addEventListener('change', async (event) => {
      try {
        await api(`/api/blocklist/${encodeURIComponent(app.id)}`, {
          method: 'PATCH',
          body: JSON.stringify({ enabled: event.target.checked })
        });
        await refreshBlocklist();
        managerNotice('Status aplikasi diperbarui.');
      } catch (error) {
        event.target.checked = app.enabled;
        managerNotice(error.message, true);
      }
    });
  });

  elements.managedApps.querySelectorAll('[data-remove-app]').forEach((button) => {
    button.addEventListener('click', () => removeApp(button.dataset.removeApp));
  });
}

function renderManagedWebsites() {
  const locked = isSessionLocked();
  elements.managedWebsites.replaceChildren();
  state.websites.forEach((website) => {
    const row = document.createElement('div');
    row.className = 'managed-row';
    row.innerHTML = `
      <span class="website-name"><strong>${escapeHtml(website.name)}</strong><small>${escapeHtml(website.domain)}</small></span>
      <button class="remove-btn" type="button" data-remove-site="${escapeHtml(website.domain)}" ${locked ? 'disabled title="Daftar terkunci selama Brick Mode"' : ''}>Hapus</button>
    `;
    elements.managedWebsites.appendChild(row);
  });
  elements.managedWebsites.querySelectorAll('[data-remove-site]').forEach((button) => {
    button.addEventListener('click', () => removeWebsite(button.dataset.removeSite));
  });
}

function renderAppChoices() {
  const choices = state.source === 'preset'
    ? state.presets.map((app) => ({ id: app.id, name: app.name, process_names: app.process_names }))
    : state.source === 'running'
      ? state.processes
      : state.installedApps;
  const search = elements.choiceSearch.value.trim().toLowerCase();
  const existingNames = new Set(state.apps.flatMap((app) => app.process_names));
  elements.appChoices.replaceChildren();

  choices.filter((choice) => {
    const label = `${choice.name || choice.process_name} ${(choice.process_names || [choice.process_name]).join(' ')}`.toLowerCase();
    return label.includes(search);
  }).forEach((choice) => {
    const name = choice.name || choice.process_name;
    const processNames = choice.process_names || [choice.process_name];
    const alreadyAdded = processNames.some((processName) => existingNames.has(processName.toLowerCase()));
    const row = document.createElement('label');
    row.className = `choice-row${alreadyAdded ? ' already-added' : ''}`;
    row.innerHTML = `
      <input type="checkbox" value="${escapeHtml(choice.id || choice.process_name)}" ${alreadyAdded ? 'disabled' : ''} />
      <span><strong>${escapeHtml(name)}</strong><small>${escapeHtml(processNames.join(', '))}</small></span>
      ${alreadyAdded ? '<em>Ditambahkan</em>' : ''}
    `;
    const checkbox = row.querySelector('input');
    checkbox.dataset.name = name;
    checkbox.dataset.processNames = JSON.stringify(processNames);
    checkbox.dataset.id = choice.id || '';
    checkbox.dataset.exePath = choice.exe_path || '';
    elements.appChoices.appendChild(row);
  });
  if (!elements.appChoices.children.length) {
    const empty = document.createElement('p');
    empty.className = 'muted-inline';
    empty.textContent = state.source === 'running'
      ? 'Tidak ada proses pengguna yang ditemukan.'
      : state.source === 'installed'
        ? 'Tidak ada aplikasi terpasang yang dapat diblokir ditemukan.'
        : 'Tidak ada aplikasi yang cocok dengan pencarian.';
    elements.appChoices.appendChild(empty);
  }
}

function renderSettings() {
  document.getElementById('bedtimeDisplay').textContent = state.settings.bedtime;
  document.getElementById('wakeDisplay').textContent = state.settings.wakeTime;
  document.getElementById('durationLabel').textContent = formatDuration(getSleepDurationMinutes());
  document.getElementById('radiusDisplay').textContent = `${state.settings.radius} meter`;
  document.getElementById('bedtimeInput').value = state.settings.bedtime;
  document.getElementById('wakeInput').value = state.settings.wakeTime;
  document.getElementById('radiusInput').value = state.settings.radius;
  document.getElementById('radiusInputLabel').textContent = `${state.settings.radius} meter`;
  document.querySelectorAll('.day-picker input').forEach((input) => {
    input.checked = state.settings.days.includes(input.value);
  });
}

const ICONS = {
  check: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round"><path d="M20 6 9 17l-5-5"/></svg>',
  info: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="10"/><path d="M12 16v-4"/><path d="M12 8h.01"/></svg>',
  bluetooth: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round"><path d="m7 7 10 10-5 5V2l5 5L7 17"/></svg>',
  chevron: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round"><path d="m9 18 6-6-6-6"/></svg>'
};

function renderSimulation() {
  const bedtimeOn = state.settings.bedtimeSimulated;
  const insideRadius = state.ble.outside === false;
  const locked = isSessionLocked();
  elements.simulateBedtimeBtn.setAttribute('aria-pressed', String(bedtimeOn));
  elements.simulateBedtimeBtn.disabled = state.syncingSimulation;
  document.getElementById('sessionCountdown').classList.toggle('hidden', !locked);
  document.getElementById('timerDisplay').textContent = formatTime(state.remainingSeconds);
  document.querySelector('.live-dot')?.classList.toggle('is-active', bedtimeOn);
  document.querySelector('.online-dot')?.classList.toggle(
    'is-active',
    Boolean(state.ble.selected_id) && state.ble.outside === false
  );

  elements.overallStatus.textContent = locked ? 'Brick Mode aktif' : 'Siap';
  elements.overallStatus.classList.toggle('is-active', locked);
  elements.modeStatus.classList.toggle('is-active', locked);
  elements.modeStatus.innerHTML = locked
    ? `<span class="mode-status-icon" aria-hidden="true">${ICONS.check}</span><span><strong>Brick Mode aktif.</strong> Aplikasi dan situs terpilih sedang diblokir.</span>`
    : bedtimeOn && insideRadius
      ? `<span class="mode-status-icon" aria-hidden="true">${ICONS.bluetooth}</span><span>Mengaktifkan simulasi Brick Mode…</span>`
      : `<span class="mode-status-icon" aria-hidden="true">${ICONS.info}</span><span>Aktifkan jam tidur dan pastikan beacon BLE berada di dalam radius.</span>`;

  const brickHeading = document.getElementById('brickHeading');
  const brickCopy = brickHeading?.nextElementSibling;
  if (brickHeading && brickCopy) {
    if (state.ble.selected_id && state.ble.signal_lost) {
      brickHeading.textContent = 'Brick-mu, di luar jangkauan.';
      brickCopy.textContent = 'Sinyal BLE menunjukkan beacon berada di luar radius deteksi.';
    } else if (state.ble.selected_id && state.ble.distance_m !== null) {
      const displayedInsideRadius = state.ble.outside === false;
      brickHeading.textContent = displayedInsideRadius
        ? 'Kamu kembali dekat Brick.'
        : 'Brick-mu, di luar jangkauan.';
      brickCopy.textContent = displayedInsideRadius
        ? 'Sinyal BLE menunjukkan beacon berada di dalam radius deteksi.'
        : 'Sinyal BLE menunjukkan beacon berada di luar radius deteksi.';
    } else if (state.ble.selected_id && state.ble.outside === true) {
      brickHeading.textContent = 'Brick-mu, di luar jangkauan.';
      brickCopy.textContent = 'Sinyal BLE menunjukkan beacon berada di luar radius deteksi.';
    } else if (insideRadius) {
      brickHeading.textContent = 'Kamu kembali dekat Brick.';
      brickCopy.textContent = 'Beacon berada di dalam radius deteksi. Sistem mengunci aplikasi selama jadwal istirahat aktif.';
    } else {
      brickHeading.textContent = 'Kamu kembali dekat Brick.';
      brickCopy.textContent = 'Hubungkan beacon BLE untuk mendeteksi radius.';
    }
  }

  renderBleStatus();
  if (locked && !elements.blockOverlay.classList.contains('hidden')) {
    return;
  }
  if (!locked) elements.blockOverlay.classList.add('hidden');
}

function renderAll() {
  renderSettings();
  renderAppList();
  renderManagedApps();
  renderManagedWebsites();
  renderAppChoices();
  renderSimulation();
}

function renderBleStatus() {
  const select = document.getElementById('bleDeviceSelect');
  const scanButton = document.getElementById('bleScanBtn');
  const calibrateButton = document.getElementById('bleCalibrateBtn');
  const status = document.getElementById('bleSignalStatus');
  const previousValue = state.ble.selected_id || state.settings.beaconId || '';
  select.replaceChildren(new Option('Pilih beacon ESP32-C3', ''));
  state.ble.devices.forEach((device) => {
    const option = new Option(
      `${device.name} · ${device.rssi} dBm`,
      device.id
    );
    select.add(option);
  });
  if (previousValue && !state.ble.devices.some((device) => device.id === previousValue)) {
    select.add(new Option(state.ble.selected_name || previousValue, previousValue));
  }
  select.value = previousValue;
  select.disabled = !state.ble.scanning && !previousValue;
  scanButton.textContent = state.ble.scanning ? 'Hentikan pemindaian' : 'Pindai beacon';
  calibrateButton.disabled = !state.ble.selected_id || state.ble.rssi === null;

  if (state.ble.error) {
    status.textContent = state.ble.error;
    status.classList.add('error');
  } else if (!state.ble.scanning) {
    status.textContent = 'Pemindaian BLE belum dimulai.';
    status.classList.remove('error');
  } else if (!state.ble.selected_id) {
    status.textContent = state.ble.devices.length
      ? 'Pilih beacon ESP32-C3 dari daftar untuk mengaktifkan deteksi jarak.'
      : 'Memindai sinyal BLE di sekitar...';
    status.classList.remove('error');
  } else if (state.ble.signal_lost) {
    status.textContent = `Sinyal ${state.ble.selected_name || 'beacon'} hilang; dianggap di luar radius.`;
    status.classList.remove('error');
  } else if (state.ble.rssi !== null) {
    const proximity = state.ble.outside ? 'di luar' : 'di dalam';
    status.textContent =
      `RSSI ${state.ble.rssi} dBm · estimasi ${state.ble.distance_m} m · ${proximity} radius`;
    status.classList.remove('error');
  } else {
    status.textContent = 'Menunggu sinyal dari beacon yang dipilih...';
    status.classList.remove('error');
  }
}

function managerNotice(message, isError = false) {
  elements.managerNotice.textContent = message;
  elements.managerNotice.classList.toggle('error', isError);
}

function setScenarioNotice(message, isError = false) {
  elements.scenarioNotice.textContent = message;
  elements.scenarioNotice.classList.toggle('error', isError);
}

async function refreshBlocklist() {
  const [apps, websites] = await Promise.all([api('/api/blocklist'), api('/api/websites')]);
  state.apps = apps.apps;
  state.websites = websites.websites;
  renderAppList();
  renderManagedApps();
  renderManagedWebsites();
  renderAppChoices();
}

async function refreshStatus() {
  const previousState = state.sessionStatus;
  const previousBleOutside = state.ble.outside;
  const [status, ble] = await Promise.all([
    api('/api/session/status'),
    api('/api/ble/status')
  ]);
  state.ble = ble;
  state.sessionStatus = status.state;
  state.remainingSeconds = status.remaining_seconds;
  if (previousState === 'active' && status.state === 'unlocked') {
    state.settings.bedtimeSimulated = false;
    saveSettings();
    setScenarioNotice('Waktu simulasi selesai. Brick Mode dinonaktifkan.');
  }
  renderSimulation();
  renderManagedApps();
  renderManagedWebsites();
  if (
    previousBleOutside !== state.ble.outside
    && state.settings.bedtimeSimulated
    && state.ble.selected_id
  ) {
    try {
      await syncSimulationState();
    } catch (error) {
      setScenarioNotice(error.message, true);
    }
  }
}

function hasRulesToBlock() {
  return getActiveApps().length > 0 || state.websites.length > 0;
}

async function syncSimulationState() {
  const shouldLock = state.settings.bedtimeSimulated
    && state.ble.outside === false;
  const locked = isSessionLocked();
  if (shouldLock === locked) return;
  state.syncingSimulation = true;
  setScenarioNotice('');
  renderSimulation();
  try {
    if (shouldLock) {
      if (!hasRulesToBlock()) {
        throw new Error('Tambahkan setidaknya satu aplikasi atau situs sebelum memulai simulasi.');
      }
      const minutes = getSleepDurationMinutes();
      if (minutes < 15 || minutes > 720) {
        throw new Error('Durasi istirahat harus antara 15 menit dan 12 jam.');
      }
      await api('/api/session/start', {
        method: 'POST',
        body: JSON.stringify({ minutes })
      });
      state.sessionStatus = 'active';
      state.remainingSeconds = minutes * 60;
      setScenarioNotice('Brick Mode aktif. Aplikasi yang dipilih sekarang diblokir.');
    } else {
      await api('/api/session/stop', { method: 'POST', body: JSON.stringify({}) });
      state.sessionStatus = 'unlocked';
      state.remainingSeconds = 0;
      setScenarioNotice('Simulasi dihentikan. Aplikasi yang dibatasi sudah dibuka.');
    }
  } finally {
    state.syncingSimulation = false;
    saveSettings();
    renderSimulation();
    renderManagedApps();
    renderManagedWebsites();
  }
}

async function toggleBedtimeSimulation() {
  if (state.syncingSimulation) return;
  const previous = state.settings.bedtimeSimulated;
  state.settings.bedtimeSimulated = !previous;
  saveSettings();
  renderSimulation();
  try {
    await syncSimulationState();
  } catch (error) {
    state.settings.bedtimeSimulated = previous;
    saveSettings();
    renderSimulation();
    setScenarioNotice(error.message, true);
    if (!hasRulesToBlock() && !elements.manager.open) openManager('apps');
  }
}

async function removeApp(appId) {
  try {
    await api(`/api/blocklist/${encodeURIComponent(appId)}`, { method: 'DELETE' });
    await refreshBlocklist();
    managerNotice('Aplikasi dihapus dari daftar.');
  } catch (error) {
    managerNotice(error.message, true);
  }
}

async function removeWebsite(domain) {
  try {
    await api(`/api/websites/${encodeURIComponent(domain)}`, { method: 'DELETE' });
    await refreshBlocklist();
    managerNotice('Situs dihapus dari daftar.');
  } catch (error) {
    managerNotice(error.message, true);
  }
}

async function addSelectedApps() {
  const selected = [...elements.appChoices.querySelectorAll('input:checked')];
  if (!selected.length) {
    managerNotice('Pilih setidaknya satu aplikasi.', true);
    return;
  }
  try {
    for (const checkbox of selected) {
      await api('/api/blocklist', {
        method: 'POST',
        body: JSON.stringify({
          id: checkbox.dataset.id || undefined,
          name: checkbox.dataset.name,
          process_names: JSON.parse(checkbox.dataset.processNames || '[]'),
          exe_path: checkbox.dataset.exePath || undefined,
          source: state.source
        })
      });
    }
    await refreshBlocklist();
    managerNotice(`${selected.length} aplikasi ditambahkan.`);
  } catch (error) {
    managerNotice(error.message, true);
    await refreshBlocklist();
  }
}

async function browseExecutable() {
  try {
    const result = await api('/api/blocklist/browse', {
      method: 'POST',
      body: JSON.stringify({})
    });
    if (result.cancelled) {
      managerNotice('Pemilihan aplikasi dibatalkan.');
      return;
    }
    await refreshBlocklist();
    managerNotice(`${result.app.name} ditambahkan.`);
  } catch (error) {
    managerNotice(error.message, true);
  }
}

async function addWebsite(event) {
  event.preventDefault();
  const input = document.getElementById('websiteDomain');
  try {
    await api('/api/websites', {
      method: 'POST',
      body: JSON.stringify({ domain: input.value })
    });
    input.value = '';
    await refreshBlocklist();
    managerNotice('Situs ditambahkan ke daftar blokir.');
  } catch (error) {
    managerNotice(error.message, true);
  }
}

function openManager(tab = 'apps') {
  setManagerTab(tab);
  managerNotice('');
  elements.manager.showModal();
}

function setManagerTab(tab) {
  state.managerTab = tab;
  const appsSelected = tab === 'apps';
  const appsTab = document.getElementById('appsTab');
  const websitesTab = document.getElementById('websitesTab');
  appsTab.setAttribute('aria-selected', String(appsSelected));
  appsTab.toggleAttribute('focusgroupstart', appsSelected);
  websitesTab.setAttribute('aria-selected', String(!appsSelected));
  websitesTab.toggleAttribute('focusgroupstart', !appsSelected);
  const appsView = document.getElementById('appsView');
  const websitesView = document.getElementById('websitesView');
  appsView.hidden = !appsSelected;
  if (appsSelected) {
    websitesView.setAttribute('hidden', 'until-found');
  } else {
    websitesView.removeAttribute('hidden');
  }
}

async function selectSource(source) {
  state.source = source;
  document.querySelectorAll('.source-btn').forEach((button) => {
    button.classList.toggle('selected', button.dataset.source === source);
  });
  const browse = source === 'browse';
  document.getElementById('choiceSourceView').hidden = browse;
  document.getElementById('browseSourceView').hidden = !browse;
  if (source === 'running') {
    try {
      const result = await api('/api/processes/running');
      state.processes = result.processes.map((process) => ({
        ...process,
        name: process.process_name,
        process_names: [process.process_name]
      }));
    } catch (error) {
      managerNotice(error.message, true);
    }
  } else if (source === 'installed') {
    try {
      const result = await api('/api/apps/installed');
      state.installedApps = result.apps;
    } catch (error) {
      managerNotice(error.message, true);
      state.installedApps = [];
    }
  }
  renderAppChoices();
}

function showBlockedOverlay(event) {
  const description = event.process_name
    ? `${event.process_name} ditutup selama Brick Mode.`
    : `${event.website || 'Situs yang dibatasi'} diblokir pada jendela Chrome Brick Up.`;
  document.getElementById('overlayHeading').textContent = 'Saatnya meletakkan ponsel.';
  document.getElementById('overlayMessage').textContent = description;
  elements.blockOverlay.classList.remove('hidden');
}

function connectEvents() {
  const eventSource = new EventSource(`/api/events?token=${encodeURIComponent(API_TOKEN)}`);
  eventSource.addEventListener('blocked', (event) => showBlockedOverlay(JSON.parse(event.data)));
  eventSource.addEventListener('state_changed', () => refreshStatus().catch((error) => {
    console.error('Status Brick Mode tidak dapat diperbarui:', error);
  }));
  eventSource.onerror = () => {
    elements.overallStatus.title = 'Menghubungkan ulang ke agent lokal...';
  };
}

function openSettings() {
  renderSettings();
  elements.settingsNotice.textContent = '';
  elements.settingsNotice.classList.remove('error');
  setView('schedule');
}

async function saveSleepSettings(event) {
  event.preventDefault();
  if (isSessionLocked()) {
    elements.settingsNotice.textContent = 'Matikan salah satu simulasi sebelum mengubah jadwal atau radius Brick.';
    return;
  }
  const days = [...document.querySelectorAll('.day-picker input:checked')].map((input) => input.value);
  if (!days.length) {
    elements.settingsNotice.textContent = 'Pilih setidaknya satu hari untuk jadwal istirahat.';
    return;
  }
  const bedtime = document.getElementById('bedtimeInput').value;
  const wakeTime = document.getElementById('wakeInput').value;
  const start = parseClock(bedtime);
  const end = parseClock(wakeTime);
  const duration = (end - start + 1440) % 1440 || 1440;
  if (duration < 15 || duration > 720) {
    elements.settingsNotice.textContent = 'Jadwal harus berdurasi antara 15 menit dan 12 jam.';
    return;
  }
  const radius = Number(document.getElementById('radiusInput').value);
  try {
    const ble = await api('/api/ble/config', {
      method: 'POST',
      body: JSON.stringify({
        device_id: state.ble.selected_id || state.settings.beaconId,
        radius,
        reference_rssi: state.settings.referenceRssi
      })
    });
    state.ble = ble;
  } catch (error) {
    elements.settingsNotice.textContent = error.message;
    elements.settingsNotice.classList.add('error');
    return;
  }
  elements.settingsNotice.classList.remove('error');
  state.settings.bedtime = bedtime;
  state.settings.wakeTime = wakeTime;
  state.settings.radius = radius;
  state.settings.days = days;
  saveSettings();
  renderSettings();
  elements.settingsNotice.textContent = 'Jadwal tersimpan.';
  elements.settingsNotice.classList.remove('error');
}

function renderOnboarding() {
  const step = onboardingSteps[onboardingIndex];
  document.getElementById('onboardingEyebrow').textContent = step.eyebrow;
  document.getElementById('onboardingTitle').innerHTML = step.title;
  document.getElementById('onboardingCopy').textContent = step.copy;
  document.getElementById('onboardingNextBtn').innerHTML =
    onboardingIndex === onboardingSteps.length - 1
      ? 'Mulai Brick Up'
      : `Lanjut <span aria-hidden="true">${ICONS.chevron}</span>`;
  document.getElementById('onboardingSkipBtn').classList.toggle(
    'hidden',
    onboardingIndex === onboardingSteps.length - 1
  );
  const progress = document.getElementById('onboardingProgress');
  progress.replaceChildren();
  onboardingSteps.forEach((_, index) => {
    const marker = document.createElement('span');
    marker.classList.toggle('active', index === onboardingIndex);
    progress.appendChild(marker);
  });
}

function finishOnboarding() {
  localStorage.setItem(ONBOARDING_KEY, 'complete');
  document.getElementById('onboardingDialog').close();
}

function showOnboardingIfNeeded() {
  if (localStorage.getItem(ONBOARDING_KEY) === 'complete') return;
  onboardingIndex = 0;
  renderOnboarding();
  document.getElementById('onboardingDialog').showModal();
}

async function checkForUpdates() {
  elements.checkUpdatesBtn.disabled = true;
  elements.updateStatus.classList.remove('error');
  elements.updateStatus.textContent = 'Memeriksa GitHub Releases...';
  try {
    const update = await api('/api/update/check');
    if (!update.update_available) {
      elements.updateStatus.textContent = `Brick Up ${update.current_version} sudah versi terbaru.`;
      return;
    }
    if (!update.can_install) {
      elements.updateStatus.textContent =
        `Versi ${update.latest_version} tersedia. Jalankan pembaruan dari BrickUp.exe.`;
      return;
    }
    if (!window.confirm(`Brick Up ${update.latest_version} tersedia. Unduh dan pasang sekarang?`)) {
      elements.updateStatus.textContent = `Pembaruan ${update.latest_version} tersedia.`;
      return;
    }
    elements.updateStatus.textContent = 'Mengunduh pembaruan terverifikasi...';
    const result = await api('/api/update/install', {
      method: 'POST',
      body: JSON.stringify({})
    });
    elements.updateStatus.textContent = result.message;
  } catch (error) {
    elements.updateStatus.textContent = `Pembaruan gagal: ${error.message}`;
    elements.updateStatus.classList.add('error');
  } finally {
    elements.checkUpdatesBtn.disabled = false;
  }
}

function bindEvents() {
  elements.checkUpdatesBtn.addEventListener('click', checkForUpdates);
  document.getElementById('manageBlocklistBtn').addEventListener('click', () => openManager('apps'));
  document.getElementById('addBlocklistBtn').addEventListener('click', () => openManager('apps'));
  document.getElementById('appsNav').addEventListener('click', () => setView('blocks'));
  document.getElementById('scheduleNav').addEventListener('click', openSettings);
  document.getElementById('homeNav').addEventListener('click', () => setView('home'));
  document.getElementById('editScheduleBtn').addEventListener('click', openSettings);
  document.getElementById('editRadiusBtn').addEventListener('click', openSettings);
  document.getElementById('sleepSettingsForm').addEventListener('submit', saveSleepSettings);
  document.getElementById('radiusInput').addEventListener('input', (event) => {
    document.getElementById('radiusInputLabel').textContent = `${event.target.value} meter`;
  });
  document.getElementById('bleScanBtn').addEventListener('click', async () => {
    try {
      const ble = await api('/api/ble/scan', {
        method: 'POST',
        body: JSON.stringify({ enabled: !state.ble.scanning })
      });
      state.ble = ble;
      renderAll();
    } catch (error) {
      setScenarioNotice(error.message, true);
    }
  });
  document.getElementById('bleDeviceSelect').addEventListener('change', async (event) => {
    const previousId = state.settings.beaconId;
    state.settings.beaconId = event.target.value || null;
    try {
      const ble = await api('/api/ble/config', {
        method: 'POST',
        body: JSON.stringify({
          device_id: state.settings.beaconId,
          radius: state.settings.radius,
          reference_rssi: state.settings.referenceRssi
        })
      });
      state.ble = ble;
      saveSettings();
      renderAll();
      await syncSimulationState();
    } catch (error) {
      state.settings.beaconId = previousId;
      renderAll();
      setScenarioNotice(error.message, true);
    }
  });
  document.getElementById('bleCalibrateBtn').addEventListener('click', async () => {
    if (state.ble.rssi === null || !state.ble.selected_id) return;
    const calibrationRadius = state.settings.radius;
    try {
      state.ble = await api('/api/ble/config', {
        method: 'POST',
        body: JSON.stringify({
          device_id: state.ble.selected_id,
          radius: calibrationRadius,
          reference_rssi: state.ble.rssi,
          calibration_distance_m: calibrationRadius
        })
      });
      state.settings.referenceRssi = state.ble.reference_rssi;
      state.settings.referenceCalibrationRadius = calibrationRadius;
      saveSettings();
      setScenarioNotice(`Kalibrasi batas radius ${calibrationRadius} m selesai.`);
      renderAll();
    } catch (error) {
      setScenarioNotice(error.message, true);
    }
  });
  elements.simulateBedtimeBtn.addEventListener('click', toggleBedtimeSimulation);
  document.getElementById('closeManagerBtn').addEventListener('click', () => elements.manager.close());
  document.getElementById('returnStudyBtn').addEventListener('click', () => elements.blockOverlay.classList.add('hidden'));
  document.getElementById('appsTab').addEventListener('click', () => setManagerTab('apps'));
  document.getElementById('websitesTab').addEventListener('click', () => setManagerTab('websites'));
  document.querySelectorAll('.source-btn').forEach((button) => {
    button.addEventListener('click', () => selectSource(button.dataset.source));
  });
  document.getElementById('addAppsBtn').addEventListener('click', addSelectedApps);
  document.getElementById('browseExeBtn').addEventListener('click', browseExecutable);
  document.getElementById('addWebsiteForm').addEventListener('submit', addWebsite);
  elements.choiceSearch.addEventListener('input', renderAppChoices);
  document.getElementById('onboardingSkipBtn').addEventListener('click', finishOnboarding);
  document.getElementById('onboardingNextBtn').addEventListener('click', () => {
    if (onboardingIndex < onboardingSteps.length - 1) {
      onboardingIndex += 1;
      renderOnboarding();
      return;
    }
    finishOnboarding();
  });
}

async function initialize() {
  loadSettings();
  bindEvents();
  renderAll();
  showOnboardingIfNeeded();
  try {
    const [blocklist, websites, presets, session] = await Promise.all([
      api('/api/blocklist'),
      api('/api/websites'),
      api('/api/blocklist/presets'),
      api('/api/session/status')
    ]);
    state.apps = blocklist.apps;
    state.websites = websites.websites;
    state.presets = presets.presets;
    state.sessionStatus = session.state;
    state.remainingSeconds = session.remaining_seconds;
    state.ble = await api('/api/ble/config', {
      method: 'POST',
      body: JSON.stringify({
        device_id: state.settings.beaconId,
        radius: state.settings.radius,
        reference_rssi: state.settings.referenceRssi
      })
    });
    if (state.settings.beaconId) {
      state.ble = await api('/api/ble/scan', {
        method: 'POST',
        body: JSON.stringify({ enabled: true })
      });
    }
    renderAll();
    connectEvents();
    await syncSimulationState();
    window.setInterval(() => {
      refreshStatus().catch((error) => {
        console.error('Tidak dapat membaca status dari agent Brick Up:', error);
        elements.overallStatus.textContent = 'Agent terputus';
      });
    }, 1000);
  } catch (error) {
    elements.overallStatus.textContent = 'Agent tidak tersedia';
    elements.overallStatus.title = error.message;
    setScenarioNotice(`Tidak dapat terhubung ke agent Brick Up: ${error.message}`, true);
    elements.simulateBedtimeBtn.disabled = true;
  }
}

initialize();
