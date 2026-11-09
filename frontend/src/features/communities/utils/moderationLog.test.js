import { describe, expect, it } from 'vitest'
import { describeEntry } from './moderationLog'

describe('describeEntry', () => {
  it('describes a ban with its reason', () => {
    expect(describeEntry({ action: 'BAN', actorUsername: 'ana', targetUsername: 'eva', reason: 'spam' }))
      .toEqual({ text: '@ana expulsó a @eva', detail: 'Motivo: spam' })
  })
  it('names deleted accounts and lists the edited fields', () => {
    expect(describeEntry({ action: 'UNBAN', actorUsername: 'ana', targetUsername: null }).text).toBe('@ana readmitió a una cuenta eliminada')
    expect(describeEntry({ action: 'COMMUNITY_UPDATED', actorUsername: 'ana', reason: 'name,city' }))
      .toEqual({ text: '@ana editó los datos de la comunidad', detail: 'Cambios: nombre, ciudad' })
  })
  it('never shows raw field names (BUG-113)', () => {
    const d = (reason) => describeEntry({ action: 'COMMUNITY_UPDATED', actorUsername: 'ana', reason }).detail
    expect(d('chatEnabled')).toBe('Cambió los datos de la comunidad')
    expect(d('name,chatEnabled')).toBe('Cambios: nombre')
    expect(d('visibility,province')).toBe('Cambios: visibilidad, provincia')
    expect(d('somethingNew')).toBe('Cambió los datos de la comunidad')
  })
  it('does not break on an unknown action', () => {
    expect(describeEntry({ action: 'NEW_THING', actorUsername: 'ana' }).text).toContain('@ana')
  })

  it('tells the write mode of the chat in the sentence, not as a reason (T37)', () => {
    expect(describeEntry({ action: 'CHAT_WRITE_MODE_CHANGED', actorUsername: 'ana', reason: 'STAFF' }))
      .toEqual({ text: '@ana dejó el chat en «Solo la moderación puede escribir»', detail: null })
    expect(describeEntry({ action: 'CHAT_WRITE_MODE_CHANGED', actorUsername: 'ana', reason: 'ALL' }).text)
      .toBe('@ana permitió que todas escriban en el chat')
  })
})
