import { describe, expect, it } from 'vitest'
import { canDeleteMessage, deletedMessageText } from './messageModeration.js'

const by = (senderUsername, authorRole) => ({ id: 'm', senderUsername, authorRole, type: 'USER' })

describe('canDeleteMessage', () => {
  it('offers a plain member only her own messages (D-030)', () => {
    const ctx = { moderationRole: null, currentUsername: 'ana' }
    expect(canDeleteMessage(by('bea'), ctx)).toBe(false)
    expect(canDeleteMessage(by('ana'), ctx)).toBe(true)
  })

  it('lets the owner delete anyone, moderators included', () => {
    const ctx = { moderationRole: 'OWNER', currentUsername: 'ana' }
    expect(canDeleteMessage(by('bea'), ctx)).toBe(true)
    expect(canDeleteMessage(by('cris', 'MODERATOR'), ctx)).toBe(true)
    expect(canDeleteMessage(by('ana', 'OWNER'), ctx)).toBe(true)
  })

  it('keeps a moderator off the owner and the other moderators, but not off members or her own', () => {
    const ctx = { moderationRole: 'MODERATOR', currentUsername: 'mod' }
    expect(canDeleteMessage(by('bea'), ctx)).toBe(true)
    expect(canDeleteMessage(by('mod', 'MODERATOR'), ctx)).toBe(true)
    expect(canDeleteMessage(by('ana', 'OWNER'), ctx)).toBe(false)
    expect(canDeleteMessage(by('cris', 'MODERATOR'), ctx)).toBe(false)
  })

  it('never on system or already deleted messages', () => {
    const ctx = { moderationRole: 'OWNER', currentUsername: 'ana' }
    expect(canDeleteMessage({ type: 'SYSTEM' }, ctx)).toBe(false)
    expect(canDeleteMessage({ ...by('bea'), deleted: true }, ctx)).toBe(false)
  })
})

describe('deletedMessageText', () => {
  it('tells a deletion by moderation from one by the author', () => {
    expect(deletedMessageText({ deleted: true, deletedReason: 'MODERATION' })).toBe('Mensaje eliminado por moderación')
    expect(deletedMessageText({ deleted: true, deletedReason: 'AUTHOR' })).toBe('Mensaje eliminado')
    expect(deletedMessageText({ deleted: true })).toBe('Mensaje eliminado')
  })
})
