import { Route, Routes } from 'react-router-dom'
import { ProtectedRoute } from './auth/ProtectedRoute'
import { AppShell } from './components/layout/AppShell'
import { BranchPage } from './pages/BranchPage'
import { CreateBranchPage } from './pages/CreateBranchPage'
import { CreateRootPage } from './pages/CreateRootPage'
import { HomePage } from './pages/HomePage'
import { LoginPage } from './pages/LoginPage'
import { NotFoundPage } from './pages/NotFoundPage'
import { ProfilePage } from './pages/ProfilePage'
import { RegisterPage } from './pages/RegisterPage'
import { RootPage } from './pages/RootPage'
import { SettingsPage } from './pages/SettingsPage'
import { VerifyPage } from './pages/VerifyPage'

export default function App() {
  return (
    <Routes>
      <Route element={<AppShell />}>
        <Route index element={<HomePage />} />
        <Route path="login" element={<LoginPage />} />
        <Route path="register" element={<RegisterPage />} />
        <Route path="auth/verify" element={<VerifyPage />} />
        <Route path="r/:rootTitle" element={<RootPage />} />
        <Route path="b/:branchId" element={<BranchPage />} />
        <Route path="u/:username" element={<ProfilePage />} />

        <Route element={<ProtectedRoute />}>
          <Route path="roots/new" element={<CreateRootPage />} />
          <Route path="r/:rootTitle/new" element={<CreateBranchPage />} />
          <Route path="settings" element={<SettingsPage />} />
        </Route>

        <Route path="*" element={<NotFoundPage />} />
      </Route>
    </Routes>
  )
}
