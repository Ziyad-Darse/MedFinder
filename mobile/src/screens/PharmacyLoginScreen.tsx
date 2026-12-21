import React from 'react';
import { NativeStackScreenProps } from '@react-navigation/native-stack';
import { LoginForm } from '../components/LoginForm';
import { RootStackParamList } from '../types/navigation';

type Props = NativeStackScreenProps<RootStackParamList, 'PharmacyLogin'>;

export function PharmacyLoginScreen({ navigation }: Props) {
  return (
    <LoginForm
      expectedRole="PHARMACY"
      badge="Pharmacy"
      title="Pharmacy Sign In"
      subtitle="Sign in to manage your pharmacy inventory and reservation requests."
      registerLinkLabel="Register Pharmacy"
      onNavigateRegister={() => navigation.navigate('PharmacyRegister')}
    />
  );
}
