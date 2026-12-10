import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import TimeSelect from '@/components/TimeSelect.vue'
import { formatTime, statusLabel } from '@/utils/format'

const mountWith = (value) =>
  mount(TimeSelect, {
    props: { modelValue: value, label: 'Başlangıç', 'onUpdate:modelValue': (v) => wrapperRef.w.setProps({ modelValue: v }) },
  })
const wrapperRef = {}

describe('TimeSelect', () => {
  it('offers 24 hours, 00–23, and no AM/PM', () => {
    const w = (wrapperRef.w = mountWith('09:00'))
    const hours = w.findAll('select')[0].findAll('option').map((o) => o.text())

    expect(hours[0]).toBe('00')
    expect(hours.at(-1)).toBe('23')
    expect(hours).toHaveLength(24)
    expect(w.text()).not.toMatch(/AM|PM|ÖÖ|ÖS/)
  })

  it('shows the value in its two selects', () => {
    const w = (wrapperRef.w = mountWith('14:35'))
    const [hour, minute] = w.findAll('select')

    expect(hour.element.value).toBe('14')
    expect(minute.element.value).toBe('35')
  })

  it('emits HH:MM when hour or minute changes', async () => {
    const w = (wrapperRef.w = mountWith('09:00'))
    const [hour, minute] = w.findAll('select')

    await hour.setValue('17')
    await minute.setValue('45')

    expect(w.emitted('update:modelValue').map((e) => e[0])).toEqual(['17:00', '17:45'])
  })

  it('keeps a minute that is off the 5-minute step', () => {
    const w = (wrapperRef.w = mountWith('12:07'))
    expect(w.findAll('select')[1].element.value).toBe('07')
  })
})

describe('formatTime', () => {
  it('is always 24-hour', () => {
    expect(formatTime('2026-12-22T15:30:00')).toBe('15:30')
    expect(formatTime('2026-12-22T00:05:00')).toBe('00:05')
  })
})

describe('statusLabel', () => {
  const cancelled = (by) => ({ status: 'CANCELLED', start: '2099-01-01T09:00:00', cancelledBy: by })

  it('tells who cancelled, from the viewer’s point of view', () => {
    expect(statusLabel(cancelled('DOCTOR'), 'PATIENT')).toBe('Doktor iptal etti')
    expect(statusLabel(cancelled('PATIENT'), 'PATIENT')).toBe('İptal ettiniz')
    expect(statusLabel(cancelled('PATIENT'), 'DOCTOR')).toBe('Hasta iptal etti')
    expect(statusLabel(cancelled('DOCTOR'), 'DOCTOR')).toBe('İptal ettiniz')
    expect(statusLabel(cancelled('ADMIN'), 'PATIENT')).toBe('Hastane iptal etti')
    expect(statusLabel(cancelled(null), 'PATIENT')).toBe('İptal edildi') // cancelled before it was recorded
  })

  it('shows booked appointments as active or done', () => {
    expect(statusLabel({ status: 'BOOKED', start: '2099-01-01T09:00:00' }, 'PATIENT')).toBe('Aktif')
    expect(statusLabel({ status: 'BOOKED', start: '2000-01-01T09:00:00' }, 'PATIENT')).toBe('Tamamlandı')
  })
})
