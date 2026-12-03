import React, { useMemo, useState } from 'react';
import { StyleSheet, View } from 'react-native';
import { ThemeProvider, useAppTheme } from './theme/ThemeContext';
import { AppContainer } from '../di/AppContainer';
import { UserRole } from '../domain/model/Models';
import { ViewModelFactory } from './ViewModelFactory';
import { AdminHousesScreen } from './admin/houses/AdminHousesScreen';
import { useAdminHousesViewModel } from './admin/houses/AdminHousesViewModel';
import { AdminStatsScreen } from './admin/stats/AdminStatsScreen';
import { AdminUsersScreen } from './admin/users/AdminUsersScreen';
import { useAdminUsersViewModel } from './admin/users/AdminUsersViewModel';
import {
  AdminTabKey,
  BottomTabBar,
  BottomTabItem,
  UserTabKey,
} from './common/navigation/BottomTabBar';
import { LoginScreen } from './login/LoginScreen';
import { useLoginViewModel } from './login/LoginViewModel';
import { ForecastScreen } from './user/forecast/ForecastScreen';
import { useForecastViewModel } from './user/forecast/ForecastViewModel';
import { UserHomeScreen } from './user/home/UserHomeScreen';
import { useUserHomeViewModel } from './user/home/UserHomeViewModel';
import { ProposalsScreen } from './user/proposals/ProposalsScreen';
import { useProposalsViewModel } from './user/proposals/ProposalsViewModel';
import { ProfileScreen } from './user/profile/ProfileScreen';
import { SettingsScreen } from './user/settings/SettingsScreen';
import { useSettingsViewModel } from './user/settings/SettingsViewModel';

export interface AppRootProps {
  container: AppContainer;
}

export const AppRoot: React.FC<AppRootProps> = ({ container }) => (
  <ThemeProvider>
    <AppRootContent container={container} />
  </ThemeProvider>
);

const AppRootContent: React.FC<AppRootProps> = ({ container }) => {
  const { isDark, toggleTheme } = useAppTheme();
  const [activeTab, setActiveTab] = useState<UserTabKey>('home');
  const [adminTab, setAdminTab] = useState<AdminTabKey>('users');

  const factory = useMemo(() => new ViewModelFactory(container), [container]);
  const loginDeps = useMemo(() => factory.createLoginDependencies(), [factory]);
  const homeDeps = useMemo(() => factory.createHomeDependencies(), [factory]);
  const forecastDeps = useMemo(() => factory.createForecastDependencies(), [factory]);
  const proposalsDeps = useMemo(() => factory.createProposalsDependencies(), [factory]);
  const settingsDeps = useMemo(() => factory.createSettingsDependencies(), [factory]);

  const { state: loginState, user, onLogin, onLogout } = useLoginViewModel(loginDeps);
  const isAdmin = user?.role === UserRole.ADMIN;
  const houseId = user && !isAdmin ? (user.houseId ?? '1') : null;

  const homeVm = useUserHomeViewModel(homeDeps, houseId);
  const forecastVm = useForecastViewModel(forecastDeps, houseId);
  const proposalsVm = useProposalsViewModel(proposalsDeps, houseId);
  const settingsVm = useSettingsViewModel(settingsDeps, houseId);
  const adminUsersVm = useAdminUsersViewModel(container.adminRepository, isAdmin);
  const adminHousesVm = useAdminHousesViewModel(container.adminRepository, isAdmin);

  if (!user) {
    return <LoginScreen state={loginState} onLogin={onLogin} />;
  }

  if (isAdmin) {
    const adminTabs: BottomTabItem<AdminTabKey>[] = [
      { key: 'users', label: 'Users' },
      { key: 'houses', label: 'Houses' },
      { key: 'stats', label: 'Stats' },
    ];

    return (
      <View style={styles.root}>
        <View style={styles.screenArea}>
          {adminTab === 'users' ? (
            <AdminUsersScreen
              state={adminUsersVm.state}
              onRefresh={adminUsersVm.onRefresh}
              onCreateUser={adminUsersVm.onCreateUser}
              onDeleteUser={adminUsersVm.onDeleteUser}
              onLogout={onLogout}
            />
          ) : adminTab === 'houses' ? (
            <AdminHousesScreen
              state={adminHousesVm.state}
              users={adminUsersVm.state.users}
              onRefresh={adminHousesVm.onRefresh}
              onCreateHouse={adminHousesVm.onCreateHouse}
              onDeleteHouse={adminHousesVm.onDeleteHouse}
              onLogout={onLogout}
            />
          ) : (
            <AdminStatsScreen
              users={adminUsersVm.state.users}
              houses={adminHousesVm.state.houses}
              onRefresh={() => {
                adminUsersVm.onRefresh();
                adminHousesVm.onRefresh();
              }}
              onLogout={onLogout}
            />
          )}
        </View>
        <BottomTabBar
          tabs={adminTabs}
          activeTab={adminTab}
          onSelectTab={setAdminTab}
          isDark={isDark}
        />
      </View>
    );
  }

  const tabs: BottomTabItem<UserTabKey>[] = [
    { key: 'forecast', label: 'Prognoză 24h' },
    {
      key: 'proposals',
      label: 'Propuneri AI',
      badgeCount: proposalsVm.state.proposals.length,
    },
    { key: 'home', label: 'Acasă & GPS' },
    { key: 'settings', label: 'Hardware' },
    { key: 'profile', label: 'Profil' },
  ];

  return (
    <View style={styles.root}>
      <View style={styles.screenArea}>
        {activeTab === 'home' ? (
          <UserHomeScreen
            userName={user.name}
            state={homeVm.state}
            onRefresh={homeVm.onRefresh}
            onAcceptProposal={homeVm.onAccept}
            onRejectProposal={homeVm.onReject}
            onSimulateApproaching={homeVm.onSimulateApproaching}
            onSimulateLeaving={homeVm.onSimulateLeaving}
            onToggleRouteSimulation={homeVm.onToggleRouteSimulation}
            onOpenProposalsTab={() => setActiveTab('proposals')}
          />
        ) : null}

        {activeTab === 'forecast' ? (
          <ForecastScreen
            state={forecastVm.state}
            onRefresh={forecastVm.onRefresh}
          />
        ) : null}

        {activeTab === 'proposals' ? (
          <ProposalsScreen
            state={proposalsVm.state}
            onAccept={proposalsVm.onAccept}
            onReject={proposalsVm.onReject}
          />
        ) : null}

        {activeTab === 'settings' ? (
          <SettingsScreen
            user={user}
            state={settingsVm.state}
            onAddBattery={settingsVm.onAddBattery}
            onDeleteBattery={settingsVm.onDeleteBattery}
            onAddSolarPanel={settingsVm.onAddSolarPanel}
            onDeleteSolarPanel={settingsVm.onDeleteSolarPanel}
            onLogout={onLogout}
          />
        ) : null}

        {activeTab === 'profile' ? (
          <ProfileScreen
            user={user}
            isDark={isDark}
            onToggleTheme={toggleTheme}
            onLogout={onLogout}
          />
        ) : null}
      </View>

      <BottomTabBar<UserTabKey>
        tabs={tabs}
        activeTab={activeTab}
        onSelectTab={setActiveTab}
        isDark={isDark}
      />
    </View>
  );
};

const styles = StyleSheet.create({
  root: {
    flex: 1,
  },
  screenArea: {
    flex: 1,
  },
});
