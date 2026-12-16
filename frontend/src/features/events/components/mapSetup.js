import L from 'leaflet'
import markerIcon from 'leaflet/dist/images/marker-icon.png'
import markerIcon2x from 'leaflet/dist/images/marker-icon-2x.png'
import markerShadow from 'leaflet/dist/images/marker-shadow.png'

// Leaflet looks for its marker images relative to the CSS, which the bundler breaks: point them explicitly.
// BUG-172: the pin is drawn at its 25 × 41 px, but its <img> is 44 × 44 (UX-18) thanks to a transparent
// padding (.event-pin in EventMap.css); the tip stays at the bottom centre, and so does the shadow.
const pinBase = {
  iconUrl: markerIcon,
  iconRetinaUrl: markerIcon2x,
  shadowUrl: markerShadow,
  iconSize: [44, 44],
  iconAnchor: [22, 44],
  popupAnchor: [1, -34],
  shadowSize: [41, 41],
  shadowAnchor: [12, 41],
}

export const meetingIcon = L.icon({ ...pinBase, className: 'event-pin' })

// T56b: the events of the map, hers stand out in turquoise and the rest go grey (EventMap.css)
export const myEventIcon = L.icon({ ...pinBase, className: 'event-pin event-pin--mine' })
export const otherEventIcon = L.icon({ ...pinBase, className: 'event-pin event-pin--other' })

// OSM tile usage policy: visible attribution (D-005)
export const OSM_ATTRIBUTION = '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'
export const OSM_TILES = 'https://tile.openstreetmap.org/{z}/{x}/{y}.png'

// Centre of Spain, wide enough to see the peninsula, when there is no point yet
export const DEFAULT_CENTER = [40.4, -3.7]
export const DEFAULT_ZOOM = 5
