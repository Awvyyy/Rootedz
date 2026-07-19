import { describe, expect, it } from 'vitest'
import { mergePageItems } from './pagination'

describe('mergePageItems', () => {
  it('keeps page order while removing overlap by id', () => {
    const result = mergePageItems(
      [
        { branches: [{ id: 3, title: 'Newest' }, { id: 2, title: 'Original' }] },
        { branches: [{ id: 2, title: 'Updated' }, { id: 1, title: 'Oldest' }] },
      ],
      'branches',
    )

    expect(result).toEqual([
      { id: 3, title: 'Newest' },
      { id: 2, title: 'Updated' },
      { id: 1, title: 'Oldest' },
    ])
  })
})
