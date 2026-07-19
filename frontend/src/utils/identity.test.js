import { describe, expect, it } from 'vitest'
import { sameUsername } from './identity'

describe('sameUsername', () => {
  it('compares usernames without case sensitivity', () => {
    expect(sameUsername('RootKeeper', 'rootkeeper')).toBe(true)
  })

  it('rejects missing or different usernames', () => {
    expect(sameUsername(undefined, 'rootkeeper')).toBe(false)
    expect(sameUsername('rootkeeper', 'branchkeeper')).toBe(false)
  })
})
