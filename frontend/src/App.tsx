import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { App as AntApp, ConfigProvider } from 'antd'
import viVN from 'antd/locale/vi_VN'
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom'
import { AuthProvider } from './auth/AuthContext'
import { RequireAuth } from './auth/RequireAuth'
import { StaffLayout } from './layouts/StaffLayout'
import { StudentLayout } from './layouts/StudentLayout'
import { AuditLogPage } from './pages/AuditLogPage'
import { AccountsPage } from './pages/AccountsPage'
import { BuildingsPage } from './pages/BuildingsPage'
import { FrontDeskPage } from './pages/FrontDeskPage'
import { DashboardPage } from './pages/DashboardPage'
import { DebtsPage } from './pages/DebtsPage'
import { ForecastPage } from './pages/ForecastPage'
import { ChangePasswordPage } from './pages/ChangePasswordPage'
import { AssetsPage } from './pages/AssetsPage'
import { InspectionItemsPage } from './pages/InspectionItemsPage'
import { PaymentsPage } from './pages/PaymentsPage'
import { LoginPage } from './pages/LoginPage'
import { RoomTypesPage } from './pages/RoomTypesPage'
import { RoomsPage } from './pages/RoomsPage'
import { SettingsPage } from './pages/SettingsPage'
import { StudentDetailPage } from './pages/StudentDetailPage'
import { ErasureRequestsPage } from './pages/ErasureRequestsPage'
import { StudentsPage } from './pages/StudentsPage'
import { SurveyQuestionsPage } from './pages/SurveyQuestionsPage'
import { MaintenancePage } from './pages/MaintenancePage'
import { StaffingPage } from './pages/StaffingPage'
import { RoomCheckRunPage } from './pages/RoomCheckRunPage'
import { RoomChecksPage } from './pages/RoomChecksPage'
import { AnnouncementsPage } from './pages/AnnouncementsPage'
import { FamilyDaysPage } from './pages/FamilyDaysPage'
import { TerminationsPage } from './pages/TerminationsPage'
import { RoomChangesPage } from './pages/RoomChangesPage'
import { TasksPage } from './pages/TasksPage'
import { StudentHomePage } from './pages/student/StudentHomePage'
import { RegistrationPage } from './pages/student/RegistrationPage'
import { InvoicesPage } from './pages/student/InvoicesPage'
import { MyRoomPage } from './pages/student/MyRoomPage'
import { NotificationsPage } from './pages/student/NotificationsPage'
import { StudentProfilePage } from './pages/student/StudentProfilePage'
import { SurveyPage } from './pages/student/SurveyPage'
import { TermDetailPage } from './pages/TermDetailPage'
import { TermsPage } from './pages/TermsPage'
import { UtilityPeriodsPage } from './pages/UtilityPeriodsPage'
import { UtilityReadingsPage } from './pages/UtilityReadingsPage'
import { theme } from './theme'

const queryClient = new QueryClient()

export default function App() {
  return (
    <ConfigProvider locale={viVN} theme={theme}>
      <AntApp>
        <QueryClientProvider client={queryClient}>
          <AuthProvider>
            <BrowserRouter>
              <Routes>
                <Route path="/login" element={<LoginPage />} />
                <Route
                  path="/change-password"
                  element={
                    <RequireAuth area="staff">
                      <ChangePasswordPage />
                    </RequireAuth>
                  }
                />
                <Route
                  element={
                    <RequireAuth area="staff">
                      <StaffLayout />
                    </RequireAuth>
                  }
                >
                  <Route path="/" element={<DashboardPage />} />
                  <Route path="/debts" element={<DebtsPage />} />
                  <Route path="/forecast" element={<ForecastPage />} />
                  <Route path="/buildings" element={<BuildingsPage />} />
                  <Route path="/room-types" element={<RoomTypesPage />} />
                  <Route path="/rooms" element={<RoomsPage />} />
                  <Route path="/room-assets" element={<AssetsPage />} />
                  <Route path="/terms" element={<TermsPage />} />
                  <Route path="/terms/:id" element={<TermDetailPage />} />
                  <Route path="/settings" element={<SettingsPage />} />
                  <Route path="/audit-log" element={<AuditLogPage />} />
                  <Route path="/accounts" element={<AccountsPage />} />
                  <Route path="/students" element={<StudentsPage />} />
                  <Route path="/students/erasure-requests" element={<ErasureRequestsPage />} />
                  <Route path="/students/:id" element={<StudentDetailPage />} />
                  <Route path="/payments" element={<PaymentsPage />} />
                  <Route path="/survey-questions" element={<SurveyQuestionsPage />} />
                  <Route path="/front-desk" element={<FrontDeskPage />} />
                  <Route path="/tasks" element={<TasksPage />} />
                  <Route path="/maintenance" element={<MaintenancePage />} />
                  <Route path="/staffing" element={<StaffingPage />} />
                  <Route path="/room-checks" element={<RoomChecksPage />} />
                  <Route path="/room-checks/:id" element={<RoomCheckRunPage />} />
                  <Route path="/room-changes" element={<RoomChangesPage />} />
                  <Route path="/announcements" element={<AnnouncementsPage />} />
                  <Route path="/family-days" element={<FamilyDaysPage />} />
                  <Route path="/terminations" element={<TerminationsPage />} />
                  <Route path="/inspection-items" element={<InspectionItemsPage />} />
                  <Route path="/utility-readings" element={<UtilityReadingsPage />} />
                  <Route path="/utility-periods" element={<UtilityPeriodsPage />} />
                </Route>
                <Route
                  element={
                    <RequireAuth area="student">
                      <StudentLayout />
                    </RequireAuth>
                  }
                >
                  <Route path="/student" element={<StudentHomePage />} />
                  <Route path="/student/registration" element={<RegistrationPage />} />
                  <Route path="/student/room" element={<MyRoomPage />} />
                  <Route path="/student/invoices" element={<InvoicesPage />} />
                  <Route path="/student/profile" element={<StudentProfilePage />} />
                  <Route path="/student/survey" element={<SurveyPage />} />
                  <Route path="/student/notifications" element={<NotificationsPage />} />
                </Route>
                <Route path="*" element={<Navigate to="/" replace />} />
              </Routes>
            </BrowserRouter>
          </AuthProvider>
        </QueryClientProvider>
      </AntApp>
    </ConfigProvider>
  )
}
