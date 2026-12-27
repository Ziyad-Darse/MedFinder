import React from 'react';
import { ActivityIndicator, StyleSheet, View } from 'react-native';
import { NavigationContainer } from '@react-navigation/native';
import { createNativeStackNavigator } from '@react-navigation/native-stack';
import { useAuth } from '../auth/AuthContext';
import { AccountSelectScreen } from '../screens/AccountSelectScreen';
import { CustomerDashboardScreen } from '../screens/customer/CustomerDashboardScreen';
import { CustomerProfileScreen } from '../screens/customer/CustomerProfileScreen';
import { CustomerReservationsScreen } from '../screens/customer/CustomerReservationsScreen';
import { MedicineSearchScreen } from '../screens/customer/MedicineSearchScreen';
import { ReservationFormScreen } from '../screens/customer/ReservationFormScreen';
import { CustomerLoginScreen } from '../screens/CustomerLoginScreen';
import { CustomerRegisterScreen } from '../screens/CustomerRegisterScreen';
import { AddInventoryScreen } from '../screens/pharmacy/AddInventoryScreen';
import { CreateMedicineScreen } from '../screens/pharmacy/CreateMedicineScreen';
import { EditInventoryPriceScreen } from '../screens/pharmacy/EditInventoryPriceScreen';
import { EditInventoryStockScreen } from '../screens/pharmacy/EditInventoryStockScreen';
import { MedicineCatalogScreen } from '../screens/pharmacy/MedicineCatalogScreen';
import { PharmacyDashboardScreen } from '../screens/pharmacy/PharmacyDashboardScreen';
import { PharmacyInventoryScreen } from '../screens/pharmacy/PharmacyInventoryScreen';
import { PharmacyProfileScreen } from '../screens/pharmacy/PharmacyProfileScreen';
import { PharmacyReservationDetailsScreen } from '../screens/pharmacy/PharmacyReservationDetailsScreen';
import { PharmacyReservationsScreen } from '../screens/pharmacy/PharmacyReservationsScreen';
import { PharmacyLoginScreen } from '../screens/PharmacyLoginScreen';
import { PharmacyRegisterScreen } from '../screens/PharmacyRegisterScreen';
import { WelcomeScreen } from '../screens/WelcomeScreen';
import { COLORS } from '../theme/colors';
import {
  AuthStackParamList,
  CustomerStackParamList,
  PharmacyStackParamList,
} from '../types/navigation';

const AuthStack = createNativeStackNavigator<AuthStackParamList>();
const CustomerStack = createNativeStackNavigator<CustomerStackParamList>();
const PharmacyStack = createNativeStackNavigator<PharmacyStackParamList>();

const sharedHeaderOptions = {
  headerStyle: { backgroundColor: COLORS.surface },
  headerTintColor: COLORS.primary,
  headerTitleStyle: { color: COLORS.text, fontWeight: '700' as const },
  headerShadowVisible: false,
};

export function RootNavigator() {
  const { isAuthenticated, isRestoring, role } = useAuth();

  if (isRestoring) {
    return (
      <View style={styles.loadingContainer}>
        <ActivityIndicator size="large" color={COLORS.primary} />
      </View>
    );
  }

  return (
    <NavigationContainer>
      {isAuthenticated && role === 'CUSTOMER' ? (
        <CustomerStack.Navigator
          initialRouteName="CustomerDashboard"
          screenOptions={sharedHeaderOptions}
        >
          <CustomerStack.Screen
            name="CustomerDashboard"
            component={CustomerDashboardScreen}
            options={{ headerShown: false }}
          />
          <CustomerStack.Screen
            name="MedicineSearch"
            component={MedicineSearchScreen}
            options={{ title: 'Search Medicines' }}
          />
          <CustomerStack.Screen
            name="ReservationForm"
            component={ReservationFormScreen}
            options={{ title: 'Reserve Medicine' }}
          />
          <CustomerStack.Screen
            name="CustomerReservations"
            component={CustomerReservationsScreen}
            options={{ title: 'My Reservations' }}
          />
          <CustomerStack.Screen
            name="CustomerProfile"
            component={CustomerProfileScreen}
            options={{ title: 'My Profile' }}
          />
        </CustomerStack.Navigator>
      ) : isAuthenticated && role === 'PHARMACY' ? (
        <PharmacyStack.Navigator
          initialRouteName="PharmacyDashboard"
          screenOptions={sharedHeaderOptions}
        >
          <PharmacyStack.Screen
            name="PharmacyDashboard"
            component={PharmacyDashboardScreen}
            options={{ headerShown: false }}
          />
          <PharmacyStack.Screen
            name="PharmacyReservations"
            component={PharmacyReservationsScreen}
            options={{ title: 'Incoming Reservations' }}
          />
          <PharmacyStack.Screen
            name="PharmacyReservationDetails"
            component={PharmacyReservationDetailsScreen}
            options={{ title: 'Reservation Details' }}
          />
          <PharmacyStack.Screen
            name="PharmacyInventory"
            component={PharmacyInventoryScreen}
            options={{ title: 'Pharmacy Inventory' }}
          />
          <PharmacyStack.Screen
            name="MedicineCatalog"
            component={MedicineCatalogScreen}
            options={{ title: 'Medicine Catalog' }}
          />
          <PharmacyStack.Screen
            name="CreateMedicine"
            component={CreateMedicineScreen}
            options={{ title: 'Create Medicine' }}
          />
          <PharmacyStack.Screen
            name="AddInventory"
            component={AddInventoryScreen}
            options={{ title: 'Add to Inventory' }}
          />
          <PharmacyStack.Screen
            name="EditInventoryPrice"
            component={EditInventoryPriceScreen}
            options={{ title: 'Update Price' }}
          />
          <PharmacyStack.Screen
            name="EditInventoryStock"
            component={EditInventoryStockScreen}
            options={{ title: 'Update Stock' }}
          />
          <PharmacyStack.Screen
            name="PharmacyProfile"
            component={PharmacyProfileScreen}
            options={{ title: 'Pharmacy Profile' }}
          />
        </PharmacyStack.Navigator>
      ) : (
        <AuthStack.Navigator
          initialRouteName="Welcome"
          screenOptions={sharedHeaderOptions}
        >
          <AuthStack.Screen
            name="Welcome"
            component={WelcomeScreen}
            options={{ headerShown: false }}
          />
          <AuthStack.Screen
            name="AccountSelect"
            component={AccountSelectScreen}
            options={{ title: 'Account Type' }}
          />
          <AuthStack.Screen
            name="CustomerLogin"
            component={CustomerLoginScreen}
            options={{ title: 'Customer Login' }}
          />
          <AuthStack.Screen
            name="CustomerRegister"
            component={CustomerRegisterScreen}
            options={{ title: 'Customer Registration' }}
          />
          <AuthStack.Screen
            name="PharmacyLogin"
            component={PharmacyLoginScreen}
            options={{ title: 'Pharmacy Login' }}
          />
          <AuthStack.Screen
            name="PharmacyRegister"
            component={PharmacyRegisterScreen}
            options={{ title: 'Pharmacy Registration' }}
          />
        </AuthStack.Navigator>
      )}
    </NavigationContainer>
  );
}

const styles = StyleSheet.create({
  loadingContainer: {
    flex: 1,
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: COLORS.background,
  },
});
