const locale = 'en-IN'
const defaultTimezone = 'Asia/Kolkata'

/** Format backend-provided values for display. Strings preserve decimal precision in Intl. */
export function formatNumber(value: number | string | bigint, options: Intl.NumberFormatOptions = {}): string {
  // Intl.NumberFormat accepts exact numeric strings in modern browsers.
  return new Intl.NumberFormat(locale, options).format(value as number | bigint)
}

export function formatCurrency(
  amount: number | string | bigint,
  currency = 'INR',
  options: Intl.NumberFormatOptions = {},
): string {
  return formatNumber(amount, {
    ...options,
    style: 'currency',
    currency,
    currencyDisplay: currency.toUpperCase() === 'INR' ? 'symbol' : 'code',
  })
}

/** A LocalDate is a calendar date independent of timezone. */
export function formatBusinessDate(value: string): string {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(value)) throw new RangeError('Expected an ISO business date')
  const date = new Date(value + 'T00:00:00Z')
  if (!Number.isFinite(date.getTime()) || date.toISOString().slice(0, 10) !== value) {
    throw new RangeError('Invalid business date')
  }
  return new Intl.DateTimeFormat(locale, { dateStyle: 'medium', timeZone: 'UTC' }).format(date)
}

/** System timestamps include an offset and are displayed in the user's timezone. */
export function formatTimestamp(value: string | Date, timezone = defaultTimezone): string {
  if (typeof value === 'string' && !/(Z|[+-]\d{2}:\d{2})$/i.test(value)) {
    throw new RangeError('Expected a timestamp with an offset')
  }
  return new Intl.DateTimeFormat(locale, {
    dateStyle: 'medium', timeStyle: 'short', timeZone: timezone,
  }).format(new Date(value))
}
