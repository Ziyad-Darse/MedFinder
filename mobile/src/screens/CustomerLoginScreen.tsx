import React from 'react';
import { NativeStackScreenProps } from '@react-navigation/native-stack';
import { LoginForm } from '../components/LoginForm';
import { RootStackParamList } from '../types/navigation';

type Props = NativeStackScreenProps<RootStackParamList, 'CustomerLogin'>;

export function CustomerLoginScreen({ navigation }: Props) {
  return (
    <LoginForm
      expectedRole="CUSTOMER"
      badge="Customer"
      title="Customer Sign In"
      subtitle="Sign in to search medicines, compare prices, and manage your reservations."
      registerLinkLabel="Register as Customer"
      onNavigateRegister={() => navigation.navigate('CustomerRegister')}
    />
  );
}
