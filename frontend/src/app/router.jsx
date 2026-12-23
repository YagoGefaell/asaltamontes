import { Routes, Route, Navigate } from "react-router-dom";
import AuthGuard from "./guards/AuthGuard.jsx";
import PublicOnlyGuard from "./guards/PublicOnlyGuard.jsx";
import { AdminGuard } from "./guards/adminGuard.jsx";
import { AdminOnlyGuard } from "./guards/AdminOnlyGuard.jsx";
import AdminReports from "../pages/admin/AdminReports.jsx";
import AdminFeedbackScreen from "../pages/admin/AdminFeedbackScreen.jsx";
import AdminVerificationsScreen from "../pages/admin/AdminVerificationsScreen.jsx";
import AdminInvitesScreen from "../pages/admin/AdminInvitesScreen.jsx";
import AdminZonesScreen from "../pages/admin/AdminZonesScreen.jsx";
import AdminReportDetail from "../pages/admin/AdminReportDetail.jsx";
import AdminStatus from "../pages/admin/AdminStatus.jsx";
import AdminMetrics from "../pages/admin/AdminMetrics.jsx";
import AdminUsers from "../pages/admin/AdminUsers.jsx";
import AdminUserDetail from "../pages/admin/AdminUserDetail.jsx";
import AdminCommunityCaptains from "../pages/admin/AdminCommunityCaptains.jsx";
import { AdminHomeRedirect } from "./guards/AdminHomeRedirect.jsx";

import MainLayout from "../shared/layouts/MainLayout.jsx";
import StaffLayout from "./StaffLayout.jsx";
import { useAuth } from "../features/auth/hooks/useAuth.js";

import Home from "../pages/home/Home.jsx";
import Login from "../pages/access/Login.jsx";
import Register from "../pages/access/Register.jsx";
import VerifyEmail from "../pages/access/VerifyEmail.jsx";
import ForgotPassword from "../pages/access/ForgotPassword.jsx";
import ResetPassword from "../pages/access/ResetPassword.jsx";
import ConfirmEmailChange from "../pages/access/ConfirmEmailChange.jsx";
import DeleteAccount from "../pages/settings/DeleteAccount.jsx";
import DeleteAccountGoogleReturn from "../pages/settings/DeleteAccountGoogleReturn.jsx";
import AccountDeleted from "../pages/access/AccountDeleted.jsx";
import ChangeEmail from "../pages/settings/ChangeEmail.jsx";
import CreatePassword from "../pages/settings/CreatePassword.jsx";
import ChangePassword from "../pages/settings/ChangePassword.jsx";
import ExportData from "../pages/settings/ExportData.jsx";
import VerifyEmailRequired from "../pages/access/VerifyEmailRequired.jsx";
import VerifyEmailSettings from "../pages/settings/VerifyEmailSettings.jsx";
import EmailVerificationRedirect from "./EmailVerificationRedirect.jsx";
import LegalPage from "../pages/legal/LegalPage.jsx";
import PublicEvent from "../pages/events/PublicEvent.jsx";
import Access from "../pages/access/Access.jsx";
import Profile from "../pages/profile/Profile.jsx";
import AttendedEvents from "../pages/profile/AttendedEvents.jsx";
import ProfileEventsPage from "../pages/profile/ProfileEventsPage.jsx";
import ProfileCommunitiesPage from "../pages/profile/ProfileCommunitiesPage.jsx";
import UserProfile from "../pages/profile/UserProfile.jsx";
import Followers from "../pages/profile/Followers.jsx";
import Following from "../pages/profile/Following.jsx";
import Search from "../pages/search/Search.jsx";
import Messages from "../pages/messages/Messages.jsx";
import Notifications from "../pages/notifications/Notifications.jsx";
import FollowRequests from "../pages/notifications/FollowRequests.jsx";
import Communities from "../pages/communities/Communities.jsx";
import CommunityCreate from "../pages/communities/CommunityCreate.jsx";
import CommunityProfileDetail from "../pages/communities/CommunityProfileDetail.jsx";
import CommunitySettingsMenu from "../pages/communities/CommunitySettingsMenu.jsx";
import CommunityMembers from "../pages/communities/CommunityMembers.jsx";
import Events from "../pages/events/Events.jsx";
import EventDetail from "../pages/events/EventDetail.jsx";
import EventEditor from "../pages/events/EventEditor.jsx";
import EventMemory from "../pages/events/EventMemory.jsx";
import PostCreate from "../pages/posts/PostCreate.jsx";
import PostDetail from "../pages/posts/PostDetail.jsx";
import ExploreViewer from "../pages/search/ExploreViewer.jsx";
import ReportPage from "../pages/report/ReportPage.jsx";
import EditProfile from "../pages/settings/EditProfile.jsx";
import PrivacySettings from "../pages/settings/PrivacySettings.jsx";
import DmPolicySettings from "../pages/settings/DmPolicySettings.jsx";
import LanguageSettings from "../pages/settings/LanguageSettings.jsx";
import EventVisibilitySettings from "../pages/settings/EventVisibilitySettings.jsx";
import BlockedUsers from "../pages/settings/BlockedUsers.jsx";
import NotificationSettings from "../pages/settings/NotificationSettings.jsx";
import PushCheckSettings from "../pages/settings/PushCheckSettings.jsx";
import FeedbackSettings from "../pages/settings/FeedbackSettings.jsx";
import InstallSettings from "../pages/settings/InstallSettings.jsx";
import AppVersionRow from "../features/pwa/AppVersionRow.jsx";
import SecuritySettings from "../pages/settings/SecuritySettings.jsx";
import SettingsMenu from "../pages/settings/SettingsMenu.jsx";
import LegalSettings from "../pages/settings/LegalSettings.jsx";
import SettingsPage from "../shared/layouts/SettingsPage.jsx";
import CommunitySettingsSection from "../pages/communities/settings/CommunitySettingsSection.jsx";
import CommunitySettingsPage from "../shared/layouts/CommunitySettingsPage.jsx";

/**
 * The administration account (STAFF, D-041, T45b) only has the panel: nothing else is mounted for her (no bottom bar,
 * no feed, no chat) and any other address ends in /admin. The backend refuses the rest with 403 anyway.
 */
export function StaffRoutes() {
  return (
    <Routes>
      <Route element={<StaffLayout />}>
        <Route path="/admin" element={<Navigate to="/admin/status" replace />} />
        <Route path="/admin/status" element={<AdminStatus />} />
        <Route path="/admin/metrics" element={<AdminMetrics />} />
        <Route path="/admin/users" element={<AdminUsers />} />
        <Route path="/admin/reports" element={<AdminReports />} />
        <Route path="/admin/feedback" element={<AdminFeedbackScreen />} />
        <Route path="/admin/verifications" element={<AdminVerificationsScreen />} />
        <Route path="/admin/invites" element={<AdminInvitesScreen />} />
        <Route path="/admin/zones" element={<AdminZonesScreen />} />
      </Route>
      <Route path="/admin/users/:username" element={<AdminUserDetail />} />
      <Route path="/admin/communities/:slug/captains" element={<AdminCommunityCaptains />} />
      <Route path="/admin/reports/:id" element={<AdminReportDetail />} />
      <Route path="*" element={<Navigate to="/admin" replace />} />
    </Routes>
  );
}

export function AppRouter() {
  const { isStaffAccount } = useAuth();
  if (isStaffAccount) return <StaffRoutes />;

  return (
    <>
    <EmailVerificationRedirect />
    <Routes>
      {/* -------------------- PÚBLICAS -------------------- */}
      <Route element={<PublicOnlyGuard />}>
        <Route path="/access" element={<Access />} />
        <Route path="/login" element={<Login />} />
        <Route path="/register" element={<Register />} />
        <Route path="/forgot-password" element={<ForgotPassword />} />
      </Route>

      {/* Pública a propósito: se abre desde el enlace del correo, con o sin sesión */}
      <Route path="/verify-email" element={<VerifyEmail />} />
      <Route path="/reset-password" element={<ResetPassword />} />
      <Route path="/confirm-email-change" element={<ConfirmEmailChange />} />
      {/* T60b: la ficha pública de una quedada compartida (/q/<id> lleva aquí); con sesión pasa a /events/<id> */}
      <Route path="/quedada/:id" element={<PublicEvent />} />
      {/* Textos legales (T25c): públicos, se leen con o sin sesión y desde el registro */}
      <Route path="/legal/:doc" element={<LegalPage />} />
      {/* Despedida tras pedir el borrado: ya no hay sesión */}
      <Route path="/account-deleted" element={<AccountDeleted />} />

      {/* -------------------- PRIVADAS -------------------- */}
      <Route
        element={
          <AuthGuard>
            <></>
          </AuthGuard>
        }
      >
        {/* ---- Rutas con MainLayout ---- */}
        <Route path="/" element={<MainLayout />}>
          {/* One address for Inicio, so its tab is highlighted from the first screen (T29ao) */}
          <Route index element={<Navigate to="/home" replace />} />
          <Route path="home" element={<Home />} />
          <Route path="me" element={<Profile />} />
          <Route path="me/attended" element={<AttendedEvents />} />
          <Route path="me/events" element={<ProfileEventsPage />} />
          <Route path="me/communities" element={<ProfileCommunitiesPage />} />
          <Route path="users/:username" element={<UserProfile />} />
          <Route path="users/:username/attended" element={<AttendedEvents />} />
          <Route path="users/:username/events" element={<ProfileEventsPage />} />
          <Route path="users/:username/communities" element={<ProfileCommunitiesPage />} />
          <Route path="search" element={<Search />} />
          <Route path="messages" element={<Messages />} />
          <Route path="notifications" element={<Notifications />} />
          <Route path="notifications/requests" element={<FollowRequests />} />
          <Route path="communities" element={<Communities />} />
          <Route path="communities/new" element={<CommunityCreate />} />
          <Route path="communities/:slug" element={<CommunityProfileDetail />} />
          <Route path="posts/new" element={<PostCreate />} />
          <Route path="posts/:id" element={<PostDetail />} />
          <Route path="search/explore/:postId" element={<ExploreViewer />} />
          <Route path="report" element={<ReportPage />} />
          <Route path="events" element={<Events />} />
          <Route path="events/new" element={<EventEditor />} />
          <Route path="events/:id" element={<EventDetail />} />
          <Route path="events/:id/edit" element={<EventEditor />} />
          <Route path="events/:id/memory" element={<EventMemory />} />
        </Route>

        <Route path="/verify-email/required" element={<VerifyEmailRequired />} />

        {/* ---- Panel de moderación (ADMIN y MODERATOR; el backend manda) ---- */}
        <Route element={<AdminGuard />}>
          <Route path="/admin" element={<AdminHomeRedirect />} />
          <Route path="/admin/reports" element={<AdminReports />} />
          <Route path="/admin/reports/:id" element={<AdminReportDetail />} />
          <Route path="/admin/feedback" element={<AdminFeedbackScreen />} />
          <Route element={<AdminOnlyGuard />}>
            <Route path="/admin/status" element={<AdminStatus />} />
            <Route path="/admin/metrics" element={<AdminMetrics />} />
            <Route path="/admin/users" element={<AdminUsers />} />
            <Route path="/admin/users/:username" element={<AdminUserDetail />} />
            <Route path="/admin/verifications" element={<AdminVerificationsScreen />} />
            <Route path="/admin/communities/:slug/captains" element={<AdminCommunityCaptains />} />
            <Route path="/admin/invites" element={<AdminInvitesScreen />} />
            <Route path="/admin/zones" element={<AdminZonesScreen />} />
          </Route>
        </Route>

        {/* ---- Rutas de Followers/Following (sin navbar) ---- */}
        <Route path="/me/followers" element={<Followers />} />
        <Route path="/me/following" element={<Following />} />

        <Route path="/users/:username/followers" element={<Followers />} />
        <Route path="/users/:username/following" element={<Following />} />
        <Route path="/communities/:slug/members" element={<CommunityMembers />} />

        {/* ---- Rutas de Settings ---- */}
        <Route
          path="/settings"
          element={
            <SettingsPage titleKey="settings.titles.settings" backTo="/me">
              <SettingsMenu />
            </SettingsPage>
          }
        />

        <Route
          path="/settings/profile"
          element={
            <SettingsPage titleKey="settings.titles.profile" backTo="/settings">
              <EditProfile />
            </SettingsPage>
          }
        />

        <Route
          path="/settings/privacy"
          element={
            <SettingsPage titleKey="settings.titles.privacy" backTo="/settings">
              <PrivacySettings />
            </SettingsPage>
          }
        />

        <Route
          path="/settings/language"
          element={
            <SettingsPage titleKey="settings.titles.language" backTo="/settings">
              <LanguageSettings />
            </SettingsPage>
          }
        />

        <Route
          path="/settings/privacy/messages"
          element={
            <SettingsPage titleKey="settings.titles.dmPolicy" backTo="/settings/privacy">
              <DmPolicySettings />
            </SettingsPage>
          }
        />

        <Route
          path="/settings/privacy/events"
          element={
            <SettingsPage titleKey="settings.titles.eventVisibility" backTo="/settings/privacy">
              <EventVisibilitySettings />
            </SettingsPage>
          }
        />

        <Route
          path="/settings/privacy/blocked"
          element={
            <SettingsPage titleKey="settings.titles.blocked" backTo="/settings/privacy">
              <BlockedUsers />
            </SettingsPage>
          }
        />

        <Route
          path="/settings/security"
          element={
            <SettingsPage titleKey="settings.titles.security" backTo="/settings">
              <SecuritySettings />
            </SettingsPage>
          }
        />

        <Route
          path="/settings/email"
          element={
            <SettingsPage titleKey="settings.titles.changeEmail" backTo="/settings/security">
              <ChangeEmail />
            </SettingsPage>
          }
        />

        <Route
          path="/settings/password"
          element={
            <SettingsPage titleKey="settings.titles.changePassword" backTo="/settings/security">
              <ChangePassword />
            </SettingsPage>
          }
        />

        <Route
          path="/settings/password/create"
          element={
            <SettingsPage titleKey="settings.titles.createPassword" backTo="/settings/security">
              <CreatePassword />
            </SettingsPage>
          }
        />

        <Route
          path="/settings/export"
          element={
            <SettingsPage titleKey="settings.titles.export" backTo="/settings/security">
              <ExportData />
            </SettingsPage>
          }
        />

        <Route
          path="/settings/delete-account"
          element={
            <SettingsPage titleKey="settings.titles.deleteAccount" backTo="/settings/security">
              <DeleteAccount />
            </SettingsPage>
          }
        />

        <Route
          path="/settings/delete-account/google-return"
          element={
            <SettingsPage titleKey="settings.titles.deleteAccount" backTo="/settings/delete-account">
              <DeleteAccountGoogleReturn />
            </SettingsPage>
          }
        />

        <Route
          path="/settings/verify-email"
          element={
            <SettingsPage titleKey="settings.titles.verifyEmail" backTo="/settings">
              <VerifyEmailSettings />
            </SettingsPage>
          }
        />

        <Route
          path="/settings/notifications"
          element={
            <SettingsPage titleKey="settings.titles.notifications" backTo="/settings">
              <NotificationSettings />
            </SettingsPage>
          }
        />

        <Route
          path="/settings/notifications/check"
          element={
            <SettingsPage titleKey="settings.titles.pushCheck" backTo="/settings/notifications">
              <PushCheckSettings />
            </SettingsPage>
          }
        />

        <Route
          path="/settings/feedback"
          element={
            <SettingsPage titleKey="settings.titles.feedback" backTo="/settings">
              <FeedbackSettings />
            </SettingsPage>
          }
        />

        <Route
          path="/settings/version"
          element={
            <SettingsPage titleKey="settings.titles.version" backTo="/settings">
              <AppVersionRow />
            </SettingsPage>
          }
        />

        <Route
          path="/settings/legal"
          element={
            <SettingsPage titleKey="settings.titles.legal" backTo="/settings">
              <LegalSettings />
            </SettingsPage>
          }
        />

        <Route
          path="/settings/install"
          element={
            <SettingsPage titleKey="settings.titles.install" backTo="/settings">
              <InstallSettings />
            </SettingsPage>
          }
        />

        <Route
          path="/communities/:slug/settings"
          element={
            <CommunitySettingsPage>
              <CommunitySettingsMenu />
            </CommunitySettingsPage>
          }
        />

        <Route
          path="/communities/:slug/settings/:section"
          element={
            <CommunitySettingsPage>
              <CommunitySettingsSection />
            </CommunitySettingsPage>
          }
        />
      </Route>

      {/* -------------------- CATCH ALL -------------------- */}
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
    </>
  );
}
