package com.example.simbasapp.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.EventNote
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.simbasapp.data.model.UserModel
import com.example.simbasapp.ui.ViewModelFactory
import com.example.simbasapp.ui.announcement.AnnouncementListScreen
import com.example.simbasapp.ui.approval.ApprovalDetailScreen
import com.example.simbasapp.ui.approval.ApprovalListScreen
import com.example.simbasapp.ui.approval.CorrectionApprovalDetailScreen
import com.example.simbasapp.ui.approval.OvertimeApprovalDetailScreen
import com.example.simbasapp.ui.approval.ReimbursementApprovalDetailScreen
import com.example.simbasapp.ui.claim.AddOvertimeScreen
import com.example.simbasapp.ui.claim.AddReimbursementScreen
import com.example.simbasapp.ui.claim.ClaimListScreen
import com.example.simbasapp.ui.correction.AddAttendanceCorrectionScreen
import com.example.simbasapp.ui.correction.AttendanceCorrectionListScreen
import com.example.simbasapp.ui.holiday.HolidayCalendarScreen
import com.example.simbasapp.ui.home.AttendanceDetailScreen
import com.example.simbasapp.ui.home.HomeScreen
import com.example.simbasapp.ui.hr.EmployeeDirectoryScreen
import com.example.simbasapp.ui.hr.HrPayrollIssueScreen
import com.example.simbasapp.ui.leave.AddLeaveScreen
import com.example.simbasapp.ui.leave.LeaveListScreen
import com.example.simbasapp.ui.login.LoginScreen
import com.example.simbasapp.ui.payslip.PayslipDetailScreen
import com.example.simbasapp.ui.payslip.PayslipListScreen
import com.example.simbasapp.ui.payslip.PayslipPdfViewerScreen
import com.example.simbasapp.ui.settings.SettingsScreen
import com.example.simbasapp.ui.team.TeamAttendanceScreen

data class BottomNavItem(
    val title: String,
    val icon: ImageVector,
    val screen: Screen
)

@Composable
fun SimbasNavGraph(
    user: UserModel,
    factory: ViewModelFactory,
    navController: NavHostController = rememberNavController()
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val navItems = buildList {
        add(BottomNavItem("Home", Icons.Default.Home, Screen.Home))
        add(BottomNavItem("Izin", Icons.AutoMirrored.Filled.EventNote, Screen.LeaveList))
        if (user.canApproveLeave) {
            add(BottomNavItem("Approval", Icons.AutoMirrored.Filled.FactCheck, Screen.ApprovalList))
        }
        add(BottomNavItem("Gaji", Icons.Default.Payments, Screen.PayslipList))
        add(BottomNavItem("Profil", Icons.Default.Person, Screen.Settings))
    }

    val showBottomBar = user.isLogin && navItems.any { it.screen.route == currentRoute }

    androidx.compose.runtime.LaunchedEffect(user.isLogin) {
        if (user.isLogin && currentRoute == Screen.Login.route) {
            navController.navigate(Screen.Home.route) {
                popUpTo(Screen.Login.route) { inclusive = true }
            }
        } else if (!user.isLogin && currentRoute != Screen.Login.route) {
            navController.navigate(Screen.Login.route) {
                popUpTo(0) { inclusive = true }
            }
        }
    }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    navItems.forEach { item ->
                        NavigationBarItem(
                            selected = currentRoute == item.screen.route,
                            onClick = {
                                navController.navigate(item.screen.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(imageVector = item.icon, contentDescription = item.title) },
                            label = {
                                Text(
                                    text = item.title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = if (user.isLogin) Screen.Home.route else Screen.Login.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(Screen.Login.route) {
                LoginScreen(viewModel = viewModel(factory = factory))
            }
            composable(Screen.Home.route) {
                HomeScreen(
                    user = user,
                    viewModel = viewModel(factory = factory),
                    onNavigateToAttendanceDetail = { attendanceId ->
                        navController.navigate(Screen.AttendanceDetail.createRoute(attendanceId))
                    },
                    onNavigateToTeamAttendance = {
                        navController.navigate(Screen.TeamAttendance.route)
                    },
                    onNavigateToCorrectionList = {
                        navController.navigate(Screen.CorrectionList.route)
                    },
                    onNavigateToHolidayCalendar = {
                        navController.navigate(Screen.HolidayCalendar.route)
                    },
                    onNavigateToClaimList = {
                        navController.navigate(Screen.ClaimList.route)
                    },
                    onNavigateToEmployeeDirectory = {
                        navController.navigate(Screen.EmployeeDirectory.route)
                    },
                    onNavigateToHrPayrollIssue = {
                        navController.navigate(Screen.HrPayrollIssue.createRoute())
                    },
                    onNavigateToAnnouncements = {
                        navController.navigate(Screen.Announcements.route)
                    }
                )
            }
            composable(Screen.Announcements.route) {
                AnnouncementListScreen(
                    canManageAnnouncements = user.canApproveLeave,
                    viewModel = viewModel(factory = factory),
                    onNavigateBack = { navController.popBackStack() }
                )
            }
            composable(Screen.EmployeeDirectory.route) {
                EmployeeDirectoryScreen(
                    viewModel = viewModel(factory = factory),
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToIssuePayslip = { employeeId ->
                        navController.navigate(Screen.HrPayrollIssue.createRoute(employeeId))
                    }
                )
            }
            composable(
                route = Screen.HrPayrollIssue.route,
                arguments = listOf(navArgument("employeeId") {
                    type = NavType.StringType
                    defaultValue = ""
                })
            ) { backStackEntry ->
                val employeeId = backStackEntry.arguments?.getString("employeeId") ?: ""
                HrPayrollIssueScreen(
                    viewModel = viewModel(factory = factory),
                    initialEmployeeId = employeeId,
                    onNavigateBack = { navController.popBackStack() }
                )
            }
            composable(Screen.ClaimList.route) {
                ClaimListScreen(
                    viewModel = viewModel(factory = factory),
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToAddOvertime = { navController.navigate(Screen.AddOvertime.route) },
                    onNavigateToAddReimbursement = { navController.navigate(Screen.AddReimbursement.route) }
                )
            }
            composable(Screen.AddOvertime.route) {
                AddOvertimeScreen(
                    viewModel = viewModel(factory = factory),
                    onNavigateBack = { navController.popBackStack() }
                )
            }
            composable(Screen.AddReimbursement.route) {
                AddReimbursementScreen(
                    viewModel = viewModel(factory = factory),
                    onNavigateBack = { navController.popBackStack() }
                )
            }
            composable(Screen.HolidayCalendar.route) {
                HolidayCalendarScreen(
                    canManageHolidays = user.canApproveLeave,
                    viewModel = viewModel(factory = factory),
                    onNavigateBack = { navController.popBackStack() }
                )
            }
            composable(Screen.CorrectionList.route) {
                AttendanceCorrectionListScreen(
                    viewModel = viewModel(factory = factory),
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToAddCorrection = {
                        navController.navigate(Screen.AddCorrection.createRoute())
                    }
                )
            }
            composable(
                route = Screen.AddCorrection.route,
                arguments = listOf(navArgument("date") {
                    type = NavType.StringType
                    defaultValue = ""
                })
            ) { backStackEntry ->
                val date = backStackEntry.arguments?.getString("date") ?: ""
                AddAttendanceCorrectionScreen(
                    viewModel = viewModel(factory = factory),
                    initialDate = date,
                    onNavigateBack = { navController.popBackStack() }
                )
            }
            composable(Screen.TeamAttendance.route) {
                TeamAttendanceScreen(
                    viewModel = viewModel(factory = factory),
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToAttendanceDetail = { attendanceId ->
                        navController.navigate(Screen.AttendanceDetail.createRoute(attendanceId))
                    }
                )
            }
            composable(
                route = Screen.AttendanceDetail.route,
                arguments = listOf(navArgument("attendanceId") { type = NavType.StringType })
            ) { backStackEntry ->
                val attendanceId = backStackEntry.arguments?.getString("attendanceId") ?: ""
                AttendanceDetailScreen(
                    attendanceId = attendanceId,
                    viewModel = viewModel(factory = factory),
                    onNavigateBack = { navController.popBackStack() }
                )
            }
            composable(Screen.LeaveList.route) {
                LeaveListScreen(
                    viewModel = viewModel(factory = factory),
                    onNavigateToAddLeave = { navController.navigate(Screen.AddLeave.route) },
                    onNavigateToHolidayCalendar = { navController.navigate(Screen.HolidayCalendar.route) }
                )
            }
            composable(Screen.AddLeave.route) {
                AddLeaveScreen(
                    viewModel = viewModel(factory = factory),
                    onNavigateBack = { navController.popBackStack() }
                )
            }
            composable(Screen.ApprovalList.route) {
                ApprovalListScreen(
                    viewModel = viewModel(factory = factory),
                    userRole = user.role,
                    onNavigateToDetail = { leaveId ->
                        navController.navigate(Screen.ApprovalDetail.createRoute(leaveId))
                    },
                    onNavigateToCorrectionDetail = { correctionId ->
                        navController.navigate(Screen.CorrectionApprovalDetail.createRoute(correctionId))
                    },
                    onNavigateToOvertimeDetail = { overtimeId ->
                        navController.navigate(Screen.OvertimeApprovalDetail.createRoute(overtimeId))
                    },
                    onNavigateToReimbursementDetail = { reimbursementId ->
                        navController.navigate(Screen.ReimbursementApprovalDetail.createRoute(reimbursementId))
                    }
                )
            }
            composable(
                route = Screen.CorrectionApprovalDetail.route,
                arguments = listOf(navArgument("correctionId") { type = NavType.StringType })
            ) { backStackEntry ->
                val correctionId = backStackEntry.arguments?.getString("correctionId") ?: ""
                CorrectionApprovalDetailScreen(
                    correctionId = correctionId,
                    viewModel = viewModel(factory = factory),
                    onNavigateBack = { navController.popBackStack() }
                )
            }
            composable(
                route = Screen.OvertimeApprovalDetail.route,
                arguments = listOf(navArgument("overtimeId") { type = NavType.StringType })
            ) { backStackEntry ->
                val overtimeId = backStackEntry.arguments?.getString("overtimeId") ?: ""
                OvertimeApprovalDetailScreen(
                    overtimeId = overtimeId,
                    viewModel = viewModel(factory = factory),
                    onNavigateBack = { navController.popBackStack() }
                )
            }
            composable(
                route = Screen.ReimbursementApprovalDetail.route,
                arguments = listOf(navArgument("reimbursementId") { type = NavType.StringType })
            ) { backStackEntry ->
                val reimbursementId = backStackEntry.arguments?.getString("reimbursementId") ?: ""
                ReimbursementApprovalDetailScreen(
                    reimbursementId = reimbursementId,
                    viewModel = viewModel(factory = factory),
                    onNavigateBack = { navController.popBackStack() }
                )
            }
            composable(
                route = Screen.ApprovalDetail.route,
                arguments = listOf(navArgument("leaveId") { type = NavType.StringType })
            ) { backStackEntry ->
                val leaveId = backStackEntry.arguments?.getString("leaveId") ?: ""
                ApprovalDetailScreen(
                    leaveId = leaveId,
                    viewModel = viewModel(factory = factory),
                    onNavigateBack = { navController.popBackStack() }
                )
            }
            composable(Screen.PayslipList.route) {
                PayslipListScreen(
                    viewModel = viewModel(factory = factory),
                    onNavigateToDetail = { id ->
                        navController.navigate(Screen.PayslipDetail.createRoute(id))
                    }
                )
            }
            composable(
                route = Screen.PayslipDetail.route,
                arguments = listOf(navArgument("payslipId") { type = NavType.StringType })
            ) { backStackEntry ->
                val payslipId = backStackEntry.arguments?.getString("payslipId") ?: ""
                PayslipDetailScreen(
                    payslipId = payslipId,
                    viewModel = viewModel(factory = factory),
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToPdfPreview = { id ->
                        navController.navigate(Screen.PayslipPdfViewer.createRoute(id))
                    }
                )
            }
            composable(
                route = Screen.PayslipPdfViewer.route,
                arguments = listOf(navArgument("payslipId") { type = NavType.StringType })
            ) { backStackEntry ->
                val payslipId = backStackEntry.arguments?.getString("payslipId") ?: ""
                PayslipPdfViewerScreen(
                    payslipId = payslipId,
                    viewModel = viewModel(factory = factory),
                    onNavigateBack = { navController.popBackStack() }
                )
            }
            composable(Screen.Settings.route) {
                SettingsScreen(
                    user = user,
                    viewModel = viewModel(factory = factory)
                )
            }
        }
    }
}