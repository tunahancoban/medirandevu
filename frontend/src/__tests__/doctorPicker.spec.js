import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import DoctorPicker from '@/components/DoctorPicker.vue'

const AYSE = { id: 1, title: 'Uzm. Dr.', firstName: 'Ayşe', lastName: 'Yılmaz', departmentName: 'Göz', active: true }
const ALI = { id: 2, title: 'Dr.', firstName: 'Ali', lastName: 'Yıldız', departmentName: 'Kalp', active: false }

function setup(search = vi.fn().mockResolvedValue({ content: [AYSE, ALI] })) {
  const wrapper = mount(DoctorPicker, {
    props: { modelValue: null, search, 'onUpdate:modelValue': (v) => wrapper.setProps({ modelValue: v }) },
    attachTo: document.body,
  })
  return { wrapper, search }
}

async function type(wrapper, text) {
  await wrapper.find('input').setValue(text)
  vi.advanceTimersByTime(300)
  await flushPromises()
}

describe('DoctorPicker', () => {
  beforeEach(() => vi.useFakeTimers())
  afterEach(() => vi.useRealTimers())

  it('lists nobody until at least two letters are typed', async () => {
    const { wrapper, search } = setup()

    await type(wrapper, 'y')

    expect(search).not.toHaveBeenCalled()
    expect(wrapper.findAll('[role="option"]')).toHaveLength(0)
  })

  it('searches the server once typing pauses and shows the matches', async () => {
    const { wrapper, search } = setup()

    await wrapper.find('input').setValue('yı')
    await wrapper.find('input').setValue('yıl')
    vi.advanceTimersByTime(300)
    await flushPromises()

    expect(search).toHaveBeenCalledTimes(1)
    expect(search).toHaveBeenCalledWith({ q: 'yıl', size: 8 })
    const options = wrapper.findAll('[role="option"]')
    expect(options.map((o) => o.text())).toEqual([
      expect.stringContaining('Uzm. Dr. Ayşe Yılmaz'),
      expect.stringContaining('pasif'),
    ])
  })

  it('chooses with the mouse and shows the choice as a removable chip', async () => {
    const { wrapper } = setup()
    await type(wrapper, 'yıl')

    await wrapper.findAll('[role="option"]')[0].trigger('mousedown')

    expect(wrapper.emitted('update:modelValue')[0][0]).toEqual(AYSE)
    expect(wrapper.find('input').exists()).toBe(false)
    expect(wrapper.text()).toContain('Uzm. Dr. Ayşe Yılmaz')

    await wrapper.find('.chip button').trigger('click')
    expect(wrapper.emitted('update:modelValue')[1][0]).toBeNull()
  })

  it('chooses with the keyboard', async () => {
    const { wrapper } = setup()
    await type(wrapper, 'yıl')
    const input = wrapper.find('input')

    await input.trigger('keydown', { key: 'ArrowDown' })
    await input.trigger('keydown', { key: 'ArrowDown' })
    expect(input.attributes('aria-activedescendant')).toBe(wrapper.findAll('[role="option"]')[1].attributes('id'))
    await input.trigger('keydown', { key: 'Enter' })

    expect(wrapper.emitted('update:modelValue')[0][0]).toEqual(ALI)
  })

  it('ignores the answer of an older search that arrives late', async () => {
    let resolveOld
    const search = vi.fn()
      .mockImplementationOnce(() => new Promise((r) => { resolveOld = r }))
      .mockResolvedValueOnce({ content: [ALI] })
    const { wrapper } = setup(search)

    await type(wrapper, 'ay')       // slow answer
    await type(wrapper, 'ali')      // fast answer
    resolveOld({ content: [AYSE] }) // the old one lands last
    await flushPromises()

    const names = wrapper.findAll('[role="option"]').map((o) => o.text())
    expect(names).toHaveLength(1)
    expect(names[0]).toContain('Ali')
  })

  it('says so when nothing matches', async () => {
    const { wrapper } = setup(vi.fn().mockResolvedValue({ content: [] }))

    await type(wrapper, 'zzz')

    expect(wrapper.text()).toContain('Eşleşen doktor yok')
  })
})
