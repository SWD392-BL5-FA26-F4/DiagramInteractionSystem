import type { ReactNode } from 'react'
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom'
import { useAuthStore } from './store/authStore'
import LoginPage from './pages/LoginPage'
import RegisterPage from './pages/RegisterPage'
import WorkspacePage from './pages/WorkspacePage'
import DiagramEditorPage from './pages/DiagramEditorPage'
import ShareRedeemPage from './pages/ShareRedeemPage'
import ForgotPasswordPage from './pages/ForgotPasswordPage'
import OAuthCallbackPage from './pages/OAuthCallbackPage'
import InviteRedeemPage from './pages/InviteRedeemPage'

function RequireAuth({ children }: { children: ReactNode }) {
  const isAuthenticated = useAuthStore((s) => s.isAuthenticated)
  if (!isAuthenticated) return <Navigate to="/login" replace />
  return <>{children}</>
}

function RootRedirect() {
  const isAuthenticated = useAuthStore((s) => s.isAuthenticated)
  return <Navigate to={isAuthenticated ? '/workspace' : '/login'} replace />
}

export default function App() {
  return (
    <BrowserRouter>
      <Routes>
        <Route path="/" element={<RootRedirect />} />
        <Route path="/login" element={<LoginPage />} />
        <Route path="/register" element={<RegisterPage />} />
        <Route path="/forgot-password" element={<ForgotPasswordPage />} />
        <Route path="/oauth/callback" element={<OAuthCallbackPage />} />
        {/* Only public entry; redemption itself requires auth (DEC-04), enforced in page. */}
        <Route path="/share/:token" element={<ShareRedeemPage />} />
        <Route path="/invite/:token" element={<InviteRedeemPage />} />
        <Route
          path="/workspace"
          element={
            <RequireAuth>
              <WorkspacePage />
            </RequireAuth>
          }
        />
        <Route
          path="/diagrams/:diagramId"
          element={
            <RequireAuth>
              <DiagramEditorPage />
            </RequireAuth>
          }
        />
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </BrowserRouter>
  )
}
