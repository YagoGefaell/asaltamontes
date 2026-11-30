// Maquetas Q1 (T58a): piezas comunes para que la tarjeta de quedada sea literalmente la misma en todas las pantallas (UX-1).
// Solo para las maquetas estáticas; no es código de la app. Datos de ejemplo inventados.

const I = (id, cls = 'ico') => `<svg class="${cls}" aria-hidden="true"><use href="icons.svg#${id}"/></svg>`
const VERIFIED = `<svg class="verified" role="img" aria-label="verificada"><use href="icons.svg#verified"/></svg>`

const LEVEL = {
  BEGINNER: { n: 1, t: 'Principiante' },
  INTERMEDIATE: { n: 2, t: 'Medio' },
  ADVANCED: { n: 3, t: 'Avanzado' },
  ALL: { n: 'all', t: 'Todos los niveles' },
}
const TERRAIN = {
  ROAD: { i: 'road', t: 'Asfalto' },
  TRACK: { i: 'track', t: 'Pista' },
  TRAIL: { i: 'mountain', t: 'Trail' },
  MIXED: { i: 'mixed', t: 'Mixto' },
}
const levelIcon = (n) => `<span class="lvl lvl--${n}" aria-hidden="true"><i></i><i></i><i></i></span>`

function chips(e, { scroll = false, max } = {}) {
  const list = []
  if (e.km) list.push(`<span class="chip">${I('route')}${e.km} km${e.elev ? ` · ${e.elev} m+` : ''}</span>`)
  if (e.level) { const l = LEVEL[e.level]; list.push(`<span class="chip chip--level">${levelIcon(l.n)}${l.t}</span>`) }
  if (e.terrain) { const t = TERRAIN[e.terrain]; list.push(`<span class="chip">${I(t.i)}${t.t}</span>`) }
  if (e.pace) list.push(`<span class="chip">${I('clock')}${e.pace} min/km</span>`)
  const shown = max ? list.slice(0, max) : list
  return `<div class="chips${scroll ? ' chips--scroll' : ''}">${shown.join('')}</div>`
}

function faces(people = []) {
  return `<span class="faces">${people.slice(0, 3).map((p, i) => `<span class="av c${(i % 5) + 1}">${p[0]}</span>`).join('')}</span>`
}

/** «Lucía y 5 más van · 6 de 12» con sesión; «6 de 12 van» sin sesión (D-052.4). */
function who(e, { anon = false } = {}) {
  if (e.my === 'DRAFT') return `<span class="ecard__who">Solo la ves tú</span>`
  const cap = e.capacity ? ` de ${e.capacity}` : ''
  if (anon || !e.people?.length) return `<span class="ecard__who"><b>${e.going}${cap}</b> van</span>`
  if (e.people[0] === 'Tú' && e.going === 1) return `${faces(e.people)}<span class="ecard__who"><b>Vas tú</b> · 1${cap}</span>`
  const rest = e.going - 1
  return `${faces(e.people)}<span class="ecard__who"><b>${e.people[0]}</b>${rest > 0 ? ` y ${rest} más van` : ' va'}${e.capacity ? ` · ${e.going}${cap}` : ''}</span>`
}

function action(e) {
  switch (e.my) {
    case 'GOING': return `<span class="btn btn--sm btn--going">${I('check', 'ico ico--s')}Ya vas</span>`
    case 'MAYBE': return `<span class="btn btn--sm btn--secondary">Puede que sí</span>`
    case 'WAIT': return `<span class="btn btn--sm btn--wait">En espera · 3.ª</span>`
    case 'ORG': return `<span class="tag tag--org">${I('flag', 'ico ico--s')}Organizas</span>`
    case 'DRAFT': return `<span class="chip chip--draft">Borrador</span>`
    case 'CANCEL': return `<span class="chip chip--cancel">Cancelada</span>`
    case 'FULL': return `<span class="btn btn--sm btn--wait">Lista de espera</span>`
    default: return `<span class="btn btn--sm btn--primary">Voy</span>`
  }
}

function dateBlock(e) {
  if (e.live) return `<div class="ecard__date ecard__date--live" aria-hidden="true"><span class="d">Ahora</span></div>`
  return `<div class="ecard__date" aria-hidden="true"><span class="m">${e.m}</span><span class="d">${e.d}</span><span class="wd">${e.wd}</span>${e.y ? `<span class="y">${e.y}</span>` : ''}</div>`
}

function organizer(e) {
  return e.community ? `Quedada de <b>${e.community}</b>${e.verified ? VERIFIED : ''}` : `Quedada de <b>${e.host}</b>`
}

/** Tarjeta de quedada. variant: 'full' | 'compact'. opts.anon: sin sesión. */
function card(e, variant = 'full', opts = {}) {
  const cls = ['ecard', variant === 'compact' ? 'ecard--compact' : '', e.my === 'DRAFT' ? 'ecard--draft' : '', e.my === 'CANCEL' ? 'ecard--cancel' : ''].join(' ')
  const nobody = e.nobody ? `<span class="chip chip--nobody">${I('heart')}Nadie se queda atrás</span>` : ''
  return `
  <a class="${cls}" href="#">
    ${dateBlock(e)}
    <div class="ecard__head">
      <p class="ecard__when">${e.when}${e.place ? ` · <span class="muted" style="font-weight:400">${e.place}</span>` : ''}</p>
      <h3 class="ecard__title">${e.title}</h3>
      <p class="ecard__by">${organizer(e)}</p>
    </div>
    <div class="ecard__chips">${chips(e, { scroll: variant === 'compact', max: variant === 'compact' ? 2 : undefined })}${nobody && variant !== 'compact' ? `<div class="chips" style="margin-top:6px">${nobody}</div>` : ''}</div>
    <div class="ecard__foot">${who(e, opts)}${action(e)}</div>
  </a>`
}

function navBar(active) {
  const item = (id, ico, t) => `<a href="#" aria-label="${t}" class="${active === id ? 'is-active' : ''}" ${active === id ? 'aria-current="page"' : ''}>${I(ico, 'ico ico--l')}</a>`
  return `<nav class="nav" aria-label="Navegación principal">
    ${item('home', 'home', 'Inicio')}
    ${item('events', 'calendar', 'Quedadas')}
    <a href="#" class="nav__create" aria-label="Crear"><span class="plus">${I('plus', 'ico ico--l')}</span></a>
    ${item('communities', 'users', 'Comunidades')}
    ${item('me', 'user', 'Perfil')}
  </nav>`
}

/** Mapa ilustrativo (sin teselas). kind: 'zone' (zona aproximada) | 'pin' (punto exacto). */
function map(kind, note, h = 180) {
  const streets = `<svg class="streets" viewBox="0 0 390 180" preserveAspectRatio="none" aria-hidden="true">
    <path d="M-10 120 C80 100 140 140 220 110 S340 70 400 90" stroke="#fff" stroke-width="10" fill="none" opacity=".9"/>
    <path d="M60 -10 L110 200" stroke="#fff" stroke-width="7" fill="none" opacity=".8"/>
    <path d="M250 -10 C240 60 290 120 270 200" stroke="#fff" stroke-width="6" fill="none" opacity=".8"/>
    <path d="M-10 40 L400 30" stroke="#fff" stroke-width="4" fill="none" opacity=".6"/>
    <ellipse cx="300" cy="150" rx="70" ry="30" fill="#CFE3D3"/>
    <ellipse cx="40" cy="60" rx="50" ry="26" fill="#CFE3D3"/>
    <path d="M320 0 Q360 40 400 30 L400 0z" fill="#BFD9E6"/>
  </svg>`
  const mark = kind === 'zone'
    ? `<span class="map__zone" aria-hidden="true"></span>`
    : `<svg class="map__pin" viewBox="0 0 32 40" aria-hidden="true"><path d="M16 39s13-12 13-23A13 13 0 0 0 3 16c0 11 13 23 13 23z" fill="#FFA61A" stroke="#fff" stroke-width="2"/><circle cx="16" cy="16" r="5" fill="#fff"/></svg>`
  return `<div class="map" style="height:${h}px" role="img" aria-label="${kind === 'zone' ? 'Mapa con la zona aproximada' : 'Mapa con el punto de encuentro'}">${streets}${mark}${note ? `<span class="map__note">${note}</span>` : ''}<span class="map__attr">© OpenStreetMap</span></div>`
}

// Datos de ejemplo
const EV = {
  escaleras: { wd: 'mar', d: '2', m: 'dic', when: 'Mañana 19:30', place: 'Castrelos', title: 'Escaleras + trote 25 min', community: 'Asaltamontes Vigo', verified: true, km: 5, level: 'ALL', terrain: 'MIXED', pace: '6:30–7:00', going: 6, capacity: 12, people: ['Lucía', 'Marta', 'Ana'], nobody: true },
  domingo: { wd: 'dom', d: '7', m: 'dic', when: 'Este domingo 9:00', place: 'Monte da Guía', title: 'Tirada larga por el Monte da Guía', community: 'Asaltamontes Vigo', verified: true, km: 12, elev: 280, level: 'INTERMEDIATE', terrain: 'TRAIL', pace: '6:00–6:30', going: 4, capacity: null, people: ['Bea', 'Irene', 'Sara'] },
  playa: { wd: 'jue', d: '4', m: 'dic', when: 'En 3 días · 8:00', place: 'Zona de Samil', title: 'Rodaje suave por la playa', host: 'Irene', km: 7, level: 'BEGINNER', terrain: 'ROAD', pace: '7:00–7:30', going: 3, capacity: 6, people: ['Irene', 'Paula', 'Noa'], nobody: true },
  marzo: { wd: 'dom', d: '7', m: 'mar', y: '2027', when: 'Domingo 7 mar 2027 · 10:00', place: 'Coruxo', title: '8 de Marzo: carrera solidaria', community: 'Asaltamontes Vigo', verified: true, km: 8, level: 'ALL', terrain: 'ROAD', going: 23, capacity: 40, people: ['Ana', 'Bea', 'Lucía'] },
}
