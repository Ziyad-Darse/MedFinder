import React, { useState } from 'react';
import {
  ActivityIndicator,
  FlatList,
  Keyboard,
  Pressable,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { NativeStackScreenProps } from '@react-navigation/native-stack';
import { ErrorBanner } from '../../components/ErrorBanner';
import { PrimaryButton } from '../../components/PrimaryButton';
import { medicineCatalogService } from '../../services/medicineCatalogService';
import { COLORS } from '../../theme/colors';
import { MedicineDto } from '../../types/api';
import { PharmacyStackParamList } from '../../types/navigation';

type Props = NativeStackScreenProps<PharmacyStackParamList, 'MedicineCatalog'>;

export function MedicineCatalogScreen({ navigation }: Props) {
  const [query, setQuery] = useState('');
  const [results, setResults] = useState<MedicineDto[]>([]);
  const [hasSearched, setHasSearched] = useState(false);
  const [isLoading, setIsLoading] = useState(false);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);

  const handleSearch = async () => {
    const trimmed = query.trim();
    if (!trimmed) {
      setErrorMessage('Enter a medicine name to search the shared catalog.');
      return;
    }
    if (trimmed.length > 100) {
      setErrorMessage('Search query must not exceed 100 characters.');
      return;
    }

    Keyboard.dismiss();
    setIsLoading(true);
    setErrorMessage(null);
    try {
      const data = await medicineCatalogService.searchCatalog(trimmed);
      setResults(data);
      setHasSearched(true);
    } catch (error) {
      setErrorMessage(
        error instanceof Error
          ? error.message
          : 'Unable to search medicine catalog.'
      );
    } finally {
      setIsLoading(false);
    }
  };

  return (
    <SafeAreaView style={styles.safeArea} edges={['bottom']}>
      <View style={styles.controls}>
        <View style={styles.searchRow}>
          <TextInput
            style={styles.searchInput}
            placeholder="Search shared catalog (e.g. Paracetamol)"
            placeholderTextColor="#94A3B8"
            value={query}
            onChangeText={(t) => {
              setQuery(t);
              if (errorMessage) setErrorMessage(null);
            }}
            onSubmitEditing={() => {
              void handleSearch();
            }}
            returnKeyType="search"
            autoCapitalize="none"
            autoCorrect={false}
          />
          <Pressable
            onPress={() => {
              void handleSearch();
            }}
            disabled={isLoading}
            style={({ pressed }) => [
              styles.searchBtn,
              isLoading && styles.disabledBtn,
              pressed && !isLoading && styles.pressed,
            ]}
          >
            <Text style={styles.searchBtnText}>Search</Text>
          </Pressable>
        </View>

        <View style={styles.createRow}>
          <Text style={styles.helperText}>
            Can&apos;t find the medicine in the shared catalog?
          </Text>
          <Pressable
            onPress={() =>
              navigation.navigate('CreateMedicine', {
                initialName: query.trim() || undefined,
              })
            }
          >
            <Text style={styles.createLink}>+ Create New Medicine</Text>
          </Pressable>
        </View>
      </View>

      <View style={styles.body}>
        <ErrorBanner message={errorMessage} />

        {isLoading ? (
          <View style={styles.centerState}>
            <ActivityIndicator size="large" color={COLORS.primary} />
            <Text style={styles.stateText}>Searching catalog...</Text>
          </View>
        ) : (
          <FlatList
            data={results}
            keyExtractor={(item) => String(item.medicineId)}
            contentContainerStyle={styles.listContent}
            keyboardShouldPersistTaps="handled"
            renderItem={({ item }) => (
              <View style={styles.card}>
                <Text style={styles.medicineName}>{item.medicineName}</Text>
                <Text style={styles.metaText}>
                  {item.category?.trim() ? item.category : 'Uncategorized'}
                  {item.manufacturer?.trim() ? ` • ${item.manufacturer}` : ''}
                </Text>
                {item.description?.trim() ? (
                  <Text style={styles.descText}>{item.description}</Text>
                ) : null}
                <View style={styles.selectWrap}>
                  <PrimaryButton
                    title="Select & Add to Inventory"
                    onPress={() =>
                      navigation.navigate('AddInventory', { medicine: item })
                    }
                  />
                </View>
              </View>
            )}
            ListEmptyComponent={
              errorMessage ? (
                <View style={styles.emptyCard}>
                  <Text style={styles.emptyTitle}>Catalog Search Unavailable</Text>
                  <Text style={styles.emptyDesc}>
                    Could not search the shared catalog. Check your connection
                    and try again.
                  </Text>
                  <View style={styles.emptyBtnWrap}>
                    <PrimaryButton
                      title="Retry"
                      variant="secondary"
                      onPress={() => {
                        void handleSearch();
                      }}
                    />
                  </View>
                </View>
              ) : hasSearched ? (
                <View style={styles.emptyCard}>
                  <Text style={styles.emptyTitle}>No Catalog Match</Text>
                  <Text style={styles.emptyDesc}>
                    No existing medicine matched &quot;{query.trim()}&quot;. You
                    can create a new entry in the shared catalog.
                  </Text>
                  <View style={styles.emptyBtnWrap}>
                    <PrimaryButton
                      title="Create New Medicine"
                      onPress={() =>
                        navigation.navigate('CreateMedicine', {
                          initialName: query.trim() || undefined,
                        })
                      }
                    />
                  </View>
                </View>
              ) : (
                <View style={styles.emptyCard}>
                  <Text style={styles.emptyTitle}>Shared Medicine Catalog</Text>
                  <Text style={styles.emptyDesc}>
                    Search for an existing medicine first to avoid duplicates,
                    or create a new catalog entry.
                  </Text>
                </View>
              )
            }
          />
        )}
      </View>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  safeArea: {
    flex: 1,
    backgroundColor: COLORS.background,
  },
  controls: {
    backgroundColor: COLORS.surface,
    paddingHorizontal: 16,
    paddingVertical: 12,
    borderBottomWidth: 1,
    borderBottomColor: COLORS.borderSubtle,
  },
  searchRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
  },
  searchInput: {
    flex: 1,
    backgroundColor: COLORS.background,
    borderWidth: 1,
    borderColor: COLORS.border,
    borderRadius: 10,
    paddingHorizontal: 12,
    paddingVertical: 10,
    fontSize: 15,
    color: COLORS.text,
  },
  searchBtn: {
    backgroundColor: COLORS.primary,
    borderRadius: 10,
    paddingHorizontal: 16,
    paddingVertical: 11,
  },
  disabledBtn: {
    opacity: 0.6,
  },
  pressed: {
    opacity: 0.85,
  },
  searchBtnText: {
    color: COLORS.white,
    fontSize: 14,
    fontWeight: '700',
  },
  createRow: {
    marginTop: 10,
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
    flexWrap: 'wrap',
    gap: 6,
  },
  helperText: {
    fontSize: 12,
    color: COLORS.textMuted,
  },
  createLink: {
    fontSize: 13,
    fontWeight: '700',
    color: COLORS.primary,
  },
  body: {
    flex: 1,
    paddingHorizontal: 16,
    paddingTop: 14,
  },
  centerState: {
    flex: 1,
    alignItems: 'center',
    justifyContent: 'center',
    gap: 10,
  },
  stateText: {
    fontSize: 14,
    color: COLORS.textMuted,
  },
  listContent: {
    paddingBottom: 24,
  },
  card: {
    backgroundColor: COLORS.surface,
    borderRadius: 12,
    padding: 16,
    borderWidth: 1,
    borderColor: COLORS.borderSubtle,
    marginBottom: 12,
  },
  medicineName: {
    fontSize: 17,
    fontWeight: '700',
    color: COLORS.text,
    marginBottom: 3,
  },
  metaText: {
    fontSize: 13,
    color: COLORS.textMuted,
  },
  descText: {
    fontSize: 13,
    lineHeight: 19,
    color: COLORS.text,
    marginTop: 8,
  },
  selectWrap: {
    marginTop: 12,
  },
  emptyCard: {
    backgroundColor: COLORS.surface,
    borderRadius: 12,
    padding: 20,
    borderWidth: 1,
    borderColor: COLORS.borderSubtle,
    alignItems: 'center',
  },
  emptyTitle: {
    fontSize: 16,
    fontWeight: '700',
    color: COLORS.text,
    marginBottom: 6,
  },
  emptyDesc: {
    fontSize: 14,
    lineHeight: 20,
    color: COLORS.textMuted,
    textAlign: 'center',
  },
  emptyBtnWrap: {
    width: '100%',
    marginTop: 14,
  },
});
