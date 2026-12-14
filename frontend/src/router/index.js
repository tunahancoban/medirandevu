import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import HomeView from '@/views/HomeView.vue'

export function homeFor(role) {
  if (role === 'DOCTOR') return { name: 'doctor-desk' }
  if (role === 'ADMIN') return { name: 'admin-appointments' }
  return { name: 'home' }
}

const routes = [
  { path: '/', name: 'home', component: HomeView },
  { path: '/doctors', name: 'doctors', component: () => import('@/views/DoctorsView.vue') },
  {
    path: '/doctors/:id(\\d+)',
    name: 'doctor',
    component: () => import('@/views/DoctorView.vue'),
    props: (route) => ({ id: Number(route.params.id) }),
  },
  { path: '/login', name: 'login', component: () => import('@/views/LoginView.vue'), meta: { guestOnly: true } },
  { path: '/register', name: 'register', component: () => import('@/views/RegisterView.vue'), meta: { guestOnly: true } },
  {
    path: '/account',
    name: 'account',
    component: () => import('@/views/AccountView.vue'),
    meta: { roles: ['PATIENT', 'DOCTOR', 'ADMIN'] },
  },
  { path: '/profile', name: 'profile', component: () => import('@/views/ProfileView.vue'), meta: { roles: ['PATIENT'] } },
  {
    path: '/appointments',
    name: 'my-appointments',
    component: () => import('@/views/MyAppointmentsView.vue'),
    meta: { roles: ['PATIENT'] },
  },
  {
    path: '/doctor',
    name: 'doctor-desk',
    component: () => import('@/views/DoctorDeskView.vue'),
    meta: { roles: ['DOCTOR'] },
  },
  {
    path: '/doctor/schedule',
    name: 'doctor-schedule',
    component: () => import('@/views/DoctorScheduleView.vue'),
    meta: { roles: ['DOCTOR'] },
  },
  {
    path: '/admin',
    component: () => import('@/views/admin/AdminLayout.vue'),
    meta: { roles: ['ADMIN'] },
    children: [
      { path: '', redirect: { name: 'admin-appointments' } },
      { path: 'appointments', name: 'admin-appointments', component: () => import('@/views/admin/AdminAppointmentsView.vue') },
      { path: 'doctors', name: 'admin-doctors', component: () => import('@/views/admin/AdminDoctorsView.vue') },
      { path: 'departments', name: 'admin-departments', component: () => import('@/views/admin/AdminDepartmentsView.vue') },
      { path: 'patients', name: 'admin-patients', component: () => import('@/views/admin/AdminPatientsView.vue') },
    ],
  },
  { path: '/:pathMatch(.*)*', name: 'not-found', component: () => import('@/views/NotFoundView.vue') },
]

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes,
  scrollBehavior: () => ({ top: 0 }),
})

// Hides pages the user cannot use. This is only for convenience: every rule is enforced
// again by the gateway and the services, which is what actually protects the data.
router.beforeEach(async (to) => {
  const auth = useAuthStore()
  await auth.init()

  if (to.meta.guestOnly && auth.isAuthenticated) return homeFor(auth.role)

  if (to.meta.roles) {
    if (!auth.isAuthenticated) return { name: 'login', query: { redirect: to.fullPath } }
    if (!auth.hasRole(...to.meta.roles)) return homeFor(auth.role)
  }
})

export default router
