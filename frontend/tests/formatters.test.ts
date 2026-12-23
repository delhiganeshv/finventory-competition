import { describe, expect, it } from 'vitest'
import { formatBusinessDate, formatCurrency, formatNumber, formatTimestamp } from '../src/utils/formatters'

describe('localized financial presentation', () => {
  it('formats Indian grouping, signs and explicit foreign codes', () => {
    expect(formatCurrency('1245680.50')).toBe('₹12,45,680.50')
    expect(formatCurrency('-25', 'INR')).toBe('-₹25.00')
    expect(formatCurrency('25', 'INR', { signDisplay: 'exceptZero' })).toBe('+₹25.00')
    expect(formatCurrency('120', 'USD')).toMatch(/^USD\s120\.00$/)
    expect(formatCurrency('9007199254740993.12')).toBe('₹9,00,71,99,25,47,40,993.12')
    expect(formatNumber(1234567)).toBe('12,34,567')
  })

  it('preserves local calendar dates and formats instants in the selected zone', () => {
    expect(formatBusinessDate('2024-02-29')).toBe('29 Feb 2024')
    expect(() => formatBusinessDate('2025-02-29')).toThrow(RangeError)
    expect(() => formatBusinessDate('2026-01-01T00:00:00Z')).toThrow(RangeError)
    expect(formatTimestamp('2026-01-01T20:00:00Z')).toContain('2 Jan 2026')
    expect(formatTimestamp('2026-01-01T20:00:00Z', 'UTC')).toContain('1 Jan 2026')
    expect(() => formatTimestamp('2026-01-01T00:00:00')).toThrow(RangeError)
  })
})
