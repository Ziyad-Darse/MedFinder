import React, { useCallback, useMemo, useState } from 'react';
import {
  ActivityIndicator,
  Alert,
  FlatList,
  Pressable,
  RefreshControl,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { useFocusEffect } from '@react-navigation/native';
import { NativeStackScreenProps } from '@react-navigation/native-stack';
import { useAuth } from '../../auth/AuthContext';
import { ErrorBanner } from '../../components/ErrorBanner';
import { PrimaryButton } from '../../components/PrimaryButton';
import { ApiClientError } from '../../services/apiClient';
import { pharmacyInventoryService } from '../../services/pharmacyInventoryService';
import { COLORS } from '../../theme/colors';
import { InventoryItemDto } from '../../types/api';
import { PharmacyStackParamList } from '../../types/navigation';
import { formatEtb } from '../../utils/formatting';

type Props = NativeStackScreenProps<
  PharmacyStackParamList,
  'PharmacyInventory'
>;

export function PharmacyInventoryScreen({ navigation }: Props) {
  const { token, signOut } = useAuth();
  const [items, setItems] = useState<InventoryItemDto[]>([]);
  const [filterText, setFilterText] = useState('');
  const [isLoading, setIsLoading] = useState(true);
  const [isRefreshing, setIsRefreshing] = useState(false);
  const [removingMedicineId, setRemovingMedicineId] = useState<number | null>(
    null
  );
  const [errorMessage, setErrorMessage] = useState<string | null>(null);

  const loadInventory = useCallback(
    async (refresh = false) => {
      if (!token) {
        setErrorMessage('Your session has expired. Please sign in again.');
        setIsLoading(false);
        return;
      }

      if (refresh) {
        setIsRefreshing(true);
      } else {
        setIsLoading(true);
      }
      setErrorMessage(null);

      try {
        const data = await pharmacyInventoryService.listInventory(token);
        setItems(data);
      } catch (error) {
        if (error instanceof ApiClientError && error.status === 401) {
          setErrorMessage('Your session has expired. Please sign in again.');
          void signOut();
        } else {
          setErrorMessage(
            error instanceof Error
              ? error.message
              : 'Unable to load pharmacy inventory.'
          );
        }
      } finally {
        setIsLoading(false);
        setIsRefreshing(false);
      }
    },
    [token, signOut]
  );

  useFocusEffect(
    useCallback(() => {
      void loadInventory(false);
    }, [loadInventory])
  );

  const filteredItems = useMemo(() => {
    const q = filterText.trim().toLowerCase();
    if (!q) {
      return items;
    }
    return items.filter(
      (item) =>
        item.medicineName.toLowerCase().includes(q) ||
        item.category.toLowerCase().includes(q) ||
        item.manufacturer.toLowerCase().includes(q)
    );
  }, [items, filterText]);

  const executeRemove = async (item: InventoryItemDto) => {
    if (!token || removingMedicineId !== null) {
      return;
    }
    setRemovingMedicineId(item.medicineId);
    setErrorMessage(null);
    try {
      await pharmacyInventoryService.removeInventory(token, item.medicineId);
      setItems((prev) =>
        prev.filter((entry) => entry.medicineId !== item.medicineId)
      );
    } catch (error) {
      if (error instanceof ApiClientError && error.status === 401) {
        setErrorMessage('Your session has expired. Please sign in again.');
        void signOut();
      } else {
        setErrorMessage(
          error instanceof Error
            ? error.message
            : 'Unable to remove medicine from inventory.'
        );
      }
    } finally {
      setRemovingMedicineId(null);
    }
  };

  const confirmRemove = (item: InventoryItemDto) => {
    Alert.alert(
      'Remove Medicine',
      `Remove "${item.medicineName}" from your pharmacy inventory? This does not delete it from the shared catalog.`,
      [
        { text: 'Cancel', style: 'cancel' },
        {
          text: 'Remove',
          style: 'destructive',
          onPress: () => {
            void executeRemove(item);
          },
        },
      ]
    );
  };

  return (
    <SafeAreaView style={styles.safeArea} edges={['bottom']}>
      <View style={styles.topControls}>
        <TextInput
          style={styles.filterInput}
          placeholder="Filter your inventory by name, category..."
          placeholderTextColor="#94A3B8"
          value={filterText}
          onChangeText={setFilterText}
          autoCapitalize="none"
          autoCorrect={false}
          accessibilityLabel="Filter pharmacy inventory"
        />
        <PrimaryButton
          title="+ Add Medicine to Inventory"
          onPress={() => navigation.navigate('MedicineCatalog')}
        />
      </View>

      <View style={styles.container}>
        <ErrorBanner message={errorMessage} />

        {isLoading && items.length === 0 ? (
          <View
            style={styles.centerState}
            accessibilityRole="progressbar"
            accessibilityLabel="Loading pharmacy inventory"
          >
            <ActivityIndicator size="large" color={COLORS.primary} />
            <Text style={styles.stateText}>Loading pharmacy inventory...</Text>
          </View>
        ) : (
          <FlatList
            data={filteredItems}
            keyExtractor={(item) => `${item.pharmacyId}-${item.medicineId}`}
            refreshControl={
              <RefreshControl
                refreshing={isRefreshing}
                onRefresh={() => {
                  void loadInventory(true);
                }}
                colors={[COLORS.primary]}
              />
            }
            contentContainerStyle={styles.listContent}
            renderItem={({ item }) => {
              const isRemoving = removingMedicineId === item.medicineId;
              return (
                <View style={styles.card}>
                  <View style={styles.topRow}>
                    <View style={styles.titleWrap}>
                      <Text style={styles.medicineName}>
                        {item.medicineName}
                      </Text>
                      <Text style={styles.categoryText}>
                        {item.category?.trim()
                          ? item.category
                          : 'Uncategorized'}
                        {item.manufacturer?.trim()
                          ? ` • ${item.manufacturer}`
                          : ''}
                      </Text>
                    </View>
                    <View
                      style={[
                        styles.statusBadge,
                        item.available
                          ? styles.inStockBadge
                          : styles.outStockBadge,
                      ]}
                    >
                      <Text
                        style={[
                          styles.statusText,
                          item.available
                            ? styles.inStockText
                            : styles.outStockText,
                        ]}
                      >
                        {item.available ? 'In Stock' : 'Out of Stock'}
                      </Text>
                    </View>
                  </View>

                  <View style={styles.divider} />

                  <View style={styles.metricsRow}>
                    <View>
                      <Text style={styles.metricLabel}>Selling Price</Text>
                      <Text style={styles.metricValue}>
                        {formatEtb(item.price)}
                      </Text>
                    </View>
                    <View style={styles.qtyWrap}>
                      <Text style={styles.metricLabel}>Quantity Available</Text>
                      <Text style={styles.metricValue}>
                        {item.quantityAvailable}
                      </Text>
                    </View>
                  </View>

                  <View style={styles.actionsRow}>
                    <Pressable
                      onPress={() =>
                        navigation.navigate('EditInventoryPrice', { item })
                      }
                      disabled={isRemoving}
                      style={({ pressed }) => [
                        styles.actionBtn,
                        pressed && styles.pressed,
                      ]}
                    >
                      <Text style={styles.actionBtnText}>Update Price</Text>
                    </Pressable>

                    <Pressable
                      onPress={() =>
                        navigation.navigate('EditInventoryStock', { item })
                      }
                      disabled={isRemoving}
                      style={({ pressed }) => [
                        styles.actionBtn,
                        pressed && styles.pressed,
                      ]}
                    >
                      <Text style={styles.actionBtnText}>Update Stock</Text>
                    </Pressable>

                    <Pressable
                      onPress={() => confirmRemove(item)}
                      disabled={removingMedicineId !== null}
                      style={({ pressed }) => [
                        styles.removeBtn,
                        removingMedicineId !== null && styles.disabledBtn,
                        pressed && styles.pressed,
                      ]}
                    >
                      <Text style={styles.removeBtnText}>
                        {isRemoving ? '...' : 'Remove'}
                      </Text>
                    </Pressable>
                  </View>
                </View>
              );
            }}
            ListEmptyComponent={
              <View style={styles.emptyCard}>
                <Text style={styles.emptyTitle}>
                  {errorMessage
                    ? 'Unable to Load Inventory'
                    : filterText.trim()
                      ? 'No Matching Inventory'
                      : 'No Inventory Items'}
                </Text>
                <Text style={styles.emptyDesc}>
                  {errorMessage
                    ? 'Could not retrieve your pharmacy inventory. Check your connection and try again.'
                    : filterText.trim()
                      ? `No inventory items matched "${filterText.trim()}". Try another search term or clear the filter.`
                      : 'Tap "+ Add Medicine to Inventory" above to stock your first medicine.'}
                </Text>
                {errorMessage ? (
                  <View style={styles.retryWrap}>
                    <PrimaryButton
                      title="Retry"
                      variant="secondary"
                      loading={isLoading || isRefreshing}
                      onPress={() => {
                        void loadInventory(false);
                      }}
                    />
                  </View>
                ) : filterText.trim() ? (
                  <View style={styles.retryWrap}>
                    <PrimaryButton
                      title="Clear Filter"
                      variant="secondary"
                      onPress={() => setFilterText('')}
                    />
                  </View>
                ) : null}
              </View>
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
  topControls: {
    backgroundColor: COLORS.surface,
    paddingHorizontal: 16,
    paddingVertical: 12,
    borderBottomWidth: 1,
    borderBottomColor: COLORS.borderSubtle,
    gap: 10,
  },
  filterInput: {
    backgroundColor: COLORS.background,
    borderWidth: 1,
    borderColor: COLORS.border,
    borderRadius: 10,
    paddingHorizontal: 12,
    paddingVertical: 10,
    fontSize: 14,
    color: COLORS.text,
  },
  container: {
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
  topRow: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'flex-start',
    gap: 10,
  },
  titleWrap: {
    flex: 1,
  },
  medicineName: {
    fontSize: 17,
    fontWeight: '700',
    color: COLORS.text,
    marginBottom: 3,
  },
  categoryText: {
    fontSize: 13,
    color: COLORS.textMuted,
  },
  statusBadge: {
    paddingHorizontal: 10,
    paddingVertical: 4,
    borderRadius: 999,
  },
  inStockBadge: {
    backgroundColor: '#DCFCE7',
  },
  outStockBadge: {
    backgroundColor: '#F1F5F9',
  },
  statusText: {
    fontSize: 12,
    fontWeight: '700',
  },
  inStockText: {
    color: '#166534',
  },
  outStockText: {
    color: '#64748B',
  },
  divider: {
    height: 1,
    backgroundColor: COLORS.borderSubtle,
    marginVertical: 12,
  },
  metricsRow: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
  },
  qtyWrap: {
    alignItems: 'flex-end',
  },
  metricLabel: {
    fontSize: 12,
    color: COLORS.textMuted,
    marginBottom: 2,
  },
  metricValue: {
    fontSize: 17,
    fontWeight: '700',
    color: COLORS.primary,
  },
  actionsRow: {
    marginTop: 12,
    flexDirection: 'row',
    gap: 8,
  },
  actionBtn: {
    flex: 1,
    backgroundColor: COLORS.primaryLight,
    borderWidth: 1,
    borderColor: COLORS.primaryBorder,
    borderRadius: 8,
    paddingVertical: 9,
    alignItems: 'center',
  },
  actionBtnText: {
    color: COLORS.primary,
    fontSize: 12,
    fontWeight: '700',
  },
  removeBtn: {
    backgroundColor: COLORS.errorBg,
    borderWidth: 1,
    borderColor: '#FCA5A5',
    borderRadius: 8,
    paddingVertical: 9,
    paddingHorizontal: 12,
    alignItems: 'center',
  },
  removeBtnText: {
    color: COLORS.error,
    fontSize: 12,
    fontWeight: '700',
  },
  pressed: {
    opacity: 0.8,
  },
  disabledBtn: {
    opacity: 0.5,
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
  retryWrap: {
    width: '100%',
    marginTop: 14,
  },
});
