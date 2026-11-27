import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { AuthProvider, RequireAuth } from './lib/auth';
import { I18nProvider, useI18n } from './lib/i18n';
import Activate from './pages/app/Activate';
import AppLayout from './pages/app/AppLayout';
import { ConversationList, ConversationPage } from './pages/app/Conversations';
import Dashboard from './pages/app/Dashboard';
import ItemDetail from './pages/app/ItemDetail';
import ItemForm from './pages/app/ItemForm';
import ItemsList from './pages/app/ItemsList';
import Labels from './pages/app/Labels';
import Notifications from './pages/app/Notifications';
import Settings from './pages/app/Settings';
import StatsPage from './pages/app/Stats';
import { ForgotPasswordPage, LoginPage, RegisterPage, ResetPasswordPage, VerifyEmailPage } from './pages/auth/AuthPages';
import FinderConversationPage from './pages/public/FinderConversationPage';
import { FinderHomePage, FinderRecoverPage, FinderVerifyPage, TextPage } from './pages/public/FinderMiscPages';
import FinderPage from './pages/public/FinderPage';
import LandingPage from './pages/public/LandingPage';

function Texts({ k }: { k: 'privacy' | 'imprint' }) {
  const { t } = useI18n();
  return <TextPage textKey={k} title={t(k === 'privacy' ? 'common.privacy' : 'common.imprint')} />;
}

export function AppRoutes() {
  return (
    <Routes>
      <Route path="/" element={<LandingPage />} />
      <Route path="/f/:token" element={<FinderPage />} />
      <Route path="/c/:publicId" element={<FinderConversationPage />} />
      <Route path="/finder" element={<FinderHomePage />} />
      <Route path="/finder/recover" element={<FinderRecoverPage />} />
      <Route path="/finder/verify" element={<FinderVerifyPage />} />
      <Route path="/privacy" element={<Texts k="privacy" />} />
      <Route path="/imprint" element={<Texts k="imprint" />} />
      <Route path="/login" element={<LoginPage />} />
      <Route path="/register" element={<RegisterPage />} />
      <Route path="/verify-email" element={<VerifyEmailPage />} />
      <Route path="/forgot-password" element={<ForgotPasswordPage />} />
      <Route path="/reset-password" element={<ResetPasswordPage />} />
      <Route path="/app" element={<RequireAuth><AppLayout /></RequireAuth>}>
        <Route index element={<Dashboard />} />
        <Route path="items" element={<ItemsList />} />
        <Route path="items/new" element={<ItemForm />} />
        <Route path="items/:id" element={<ItemDetail />} />
        <Route path="items/:id/edit" element={<ItemForm />} />
        <Route path="conversations" element={<ConversationList />} />
        <Route path="conversations/:id" element={<ConversationPage />} />
        <Route path="notifications" element={<Notifications />} />
        <Route path="labels" element={<Labels />} />
        <Route path="activate" element={<Activate />} />
        <Route path="stats" element={<StatsPage />} />
        <Route path="settings" element={<Settings />} />
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}

export function App() {
  return (
    <I18nProvider>
      <AuthProvider>
        <BrowserRouter>
          <AppRoutes />
        </BrowserRouter>
      </AuthProvider>
    </I18nProvider>
  );
}
