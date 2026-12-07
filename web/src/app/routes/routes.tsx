import { Navigate } from 'react-router'
import type { RouteObject } from 'react-router'
import { LoginPage } from '@/features/auth'

export const routes: RouteObject[] = [
  { path: '/login', element: <LoginPage /> },
  { path: '*', element: <Navigate to="/login" replace /> },
]
