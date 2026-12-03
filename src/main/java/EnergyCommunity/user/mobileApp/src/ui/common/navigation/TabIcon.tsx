import React from 'react';
import AiDark from '../../../../assets/icons/ai_dark.svg';
import AiLight from '../../../../assets/icons/ai_light.svg';
import AllUsersDark from '../../../../assets/icons/allUsers_dark.svg';
import AllUsersLight from '../../../../assets/icons/allUsers_light.svg';
import ForecastDark from '../../../../assets/icons/forecast_dark.svg';
import ForecastLight from '../../../../assets/icons/forecast_light.svg';
import HardwareDark from '../../../../assets/icons/hardware_dark.svg';
import HardwareLight from '../../../../assets/icons/hardware_light.svg';
import HomeDark from '../../../../assets/icons/home_dark.svg';
import HomeLight from '../../../../assets/icons/home_light.svg';
import HouseAdminDark from '../../../../assets/icons/house_admin_dark.svg';
import HouseAdminLight from '../../../../assets/icons/house_admin_light.svg';
import StatsAdminDark from '../../../../assets/icons/stats_admin_dark.svg';
import StatsAdminLight from '../../../../assets/icons/stats_admin_light.svg';
import UserDark from '../../../../assets/icons/user_dark.svg';
import UserLight from '../../../../assets/icons/user_light.svg';
import { AppTabKey } from './BottomTabBar';

export interface TabIconProps {
  tabKey: AppTabKey;
  isDark: boolean;
  size?: number;
}

export const TabIcon: React.FC<TabIconProps> = ({ tabKey, isDark, size = 24 }) => {
  const Icon = (() => {
    switch (tabKey) {
      case 'forecast':
        return isDark ? ForecastDark : ForecastLight;
      case 'proposals':
        return isDark ? AiDark : AiLight;
      case 'home':
        return isDark ? HomeDark : HomeLight;
      case 'settings':
        return isDark ? HardwareDark : HardwareLight;
      case 'profile':
        return isDark ? UserDark : UserLight;
      case 'users':
        return isDark ? AllUsersDark : AllUsersLight;
      case 'houses':
        return isDark ? HouseAdminDark : HouseAdminLight;
      case 'stats':
        return isDark ? StatsAdminDark : StatsAdminLight;
    }
  })();

  return <Icon width={size} height={size} />;
};
