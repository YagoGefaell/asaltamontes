import { useCallback, useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import { FaList, FaMapMarkedAlt, FaPlus, FaSlidersH } from 'react-icons/fa'
import { useEvents } from '../../features/events/hooks/useEvents.js'
import EventCard from '../../features/events/components/EventCard.jsx'
import EventsMapSection from '../../features/events/components/EventsMapSection.jsx'
import { groupEventsByDay } from '../../features/events/utils/eventFormat.js'
import EventFilters from '../../features/events/components/EventFilters.jsx'
import { EMPTY_FILTERS, countActiveFilters, hasActiveFilters, toQueryFilters } from '../../features/events/utils/eventFilters.js'
import EmptyState from '../../shared/ui/EmptyState.jsx'
import Skeleton from '../../shared/ui/Skeleton.jsx'
import PageHeader from '../../shared/ui/PageHeader.jsx'
import Button from '../../shared/forms/Button.jsx'
import './Events.css'
import LoadMore from '../../shared/ui/LoadMore'


export default function Events() {
  const [filters, setFilters] = useState(EMPTY_FILTERS)
  const [view, setView] = useState('list')
  const [filtersOpen, setFiltersOpen] = useState(false)
  const mapView = view === 'map'
  const activeCount = countActiveFilters(filters)

  const queryFilters = useMemo(() => toQueryFilters(filters), [filters])
  const { events, setEvents, loading, loadingMore, hasMore, loadMore, error, refetch } = useEvents(queryFilters, !mapView)

  const sections = useMemo(() => groupEventsByDay(events), [events])

  const replaceEvent = useCallback(
    (updated) => setEvents((prev) => prev.map((e) => (e.id === updated.id ? { ...e, ...updated } : e))),
    [setEvents],
  )

  return (
    <div className="events-page">
      <PageHeader
        title="Quedadas"
        actions={
          <>
            <button
              type="button"
              className="events-page__filter"
              aria-label={activeCount > 0 ? `Filtros (${activeCount} activos)` : 'Filtros'}
              aria-haspopup="dialog"
              onClick={() => setFiltersOpen(true)}
            >
              <FaSlidersH aria-hidden="true" />
              {activeCount > 0 && <span className="events-page__filter-badge" aria-hidden="true">{activeCount}</span>}
            </button>
            <button
              type="button"
              aria-label={mapView ? 'Ver lista' : 'Ver mapa'}
              onClick={() => setView(mapView ? 'list' : 'map')}
            >
              {mapView ? <FaList aria-hidden="true" /> : <FaMapMarkedAlt aria-hidden="true" />}
            </button>
            <Link to="/events/new" aria-label="Crear quedada" title="Crear quedada"><FaPlus aria-hidden="true" /></Link>
          </>
        }
      />

      <EventFilters open={filtersOpen} filters={filters} onChange={setFilters} onClose={() => setFiltersOpen(false)} />

      {mapView && <EventsMapSection filters={queryFilters} />}

      {!mapView && <div className="events-list">
        {loading && [0, 1, 2].map((i) => <Skeleton key={i} height="104px" />)}

        {!loading && error && (
          <EmptyState
            title="No se han podido cargar las quedadas"
            description={error}
            action={<Button variant="outline" onClick={refetch}>Reintentar</Button>}
          />
        )}

        {!loading && !error && events.length === 0 && (
          <EmptyState
            title={hasActiveFilters(filters) ? 'Ninguna quedada con estos filtros' : 'Aún no hay quedadas'}
            description={hasActiveFilters(filters) ? 'Prueba con otras fechas o quita algún filtro.' : 'Cuando se organice alguna, aparecerá aquí.'}
            action={hasActiveFilters(filters) ? <Button variant="outline" onClick={() => setFilters(EMPTY_FILTERS)}>Quitar filtros</Button> : null}
          />
        )}

        {!loading && sections.map((section) => (
          <section key={section.key} className="events-list__section" aria-labelledby={`events-day-${section.key}`}>
            <h2 id={`events-day-${section.key}`} className="events-list__day">{section.label}</h2>
            {section.events.map((event) => (
              <EventCard key={event.id} event={event} grouped onChange={(updated) => replaceEvent(updated)} />
            ))}
          </section>
        ))}

        {!loading && <LoadMore hasMore={hasMore} loading={loadingMore} onLoadMore={loadMore} />}
      </div>}
    </div>
  )
}
