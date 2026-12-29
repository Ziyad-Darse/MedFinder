import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  ActivityIndicator,
  FlatList,
  Keyboard,
  Pressable,
  RefreshControl,
  StyleSheet,
  Switch,
  Text,
  TextInput,
  View,
} from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { NativeStackScreenProps } from '@react-navigation/native-stack';
import * as Location from 'expo-location';
import { ErrorBanner } from '../../components/ErrorBanner';
import { MedicineResultCard } from '../../components/MedicineResultCard';
import { PrimaryButton } from '../../components/PrimaryButton';
import { medicineService } from '../../services/medicineService';
import { COLORS } from '../../theme/colors';
import { MedicineSearchResultDto } from '../../types/api';
import { CustomerStackParamList } from '../../types/navigation';
import {
  filterAndRankNearbyCategoryResults,
  filterCategoryResults,
  isValidCoordinate,
  resolveNearbySearchTarget,
} from '../../utils/nearbySearch';

type Props = NativeStackScreenProps<CustomerStackParamList, 'MedicineSearch'>;

type SearchMode = 'name' | 'category' | 'compare' | 'nearby';
type SortOption = 'price' | 'nearest';

const RADIUS_OPTIONS = [5, 10, 25] as const;

function sortMedicineResults(
  items: MedicineSearchResultDto[],
  sortBy: SortOption
): MedicineSearchResultDto[] {
  const copy = [...items];
  if (sortBy === 'nearest') {
    copy.sort((a, b) => {
      const aHasDist =
        typeof a.distanceKm === 'number' && Number.isFinite(a.distanceKm);
      const bHasDist =
        typeof b.distanceKm === 'number' && Number.isFinite(b.distanceKm);
      if (aHasDist && bHasDist) {
        if (a.distanceKm! !== b.distanceKm!) {
          return a.distanceKm! - b.distanceKm!;
        }
        return a.price - b.price;
      }
      if (aHasDist) return -1;
      if (bHasDist) return 1;
      return a.price - b.price;
    });
    return copy;
  }
  copy.sort((a, b) => a.price - b.price);
  return copy;
}

export function MedicineSearchScreen({ navigation, route }: Props) {
  const initialCategory = route.params?.category?.trim() || null;

  const [query, setQuery] = useState('');
  const [inStockOnly, setInStockOnly] = useState(false);
  const [mode, setMode] = useState<SearchMode>(
    initialCategory ? 'category' : 'name'
  );
  const [sortBy, setSortBy] = useState<SortOption>('price');
  const [radiusKm, setRadiusKm] = useState<number>(10);
  const [activeCategory, setActiveCategory] = useState<string | null>(
    initialCategory
  );
  const [nearbyCategory, setNearbyCategory] = useState<string | null>(null);
  const [nearbySkippedMissingCoords, setNearbySkippedMissingCoords] =
    useState<number>(0);
  const [comparedMedicine, setComparedMedicine] = useState<string | null>(null);

  const [results, setResults] = useState<MedicineSearchResultDto[]>([]);
  const [previousResults, setPreviousResults] = useState<
    MedicineSearchResultDto[] | null
  >(null);
  const [hasSearched, setHasSearched] = useState(false);
  const [isLoading, setIsLoading] = useState(false);
  const [isLocating, setIsLocating] = useState(false);
  const [isRefreshing, setIsRefreshing] = useState(false);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const [errorType, setErrorType] = useState<
    'network' | 'location' | 'validation' | null
  >(null);

  const showError = (
    message: string,
    type: 'network' | 'location' | 'validation'
  ) => {
    setErrorMessage(message);
    setErrorType(type);
  };

  const clearError = () => {
    setErrorMessage(null);
    setErrorType(null);
  };

  const lastRequestKeyRef = useRef<string | null>(null);
  const lastCoordsRef = useRef<{ latitude: number; longitude: number } | null>(
    null
  );
  const previousModeRef = useRef<SearchMode>('name');
  const previousSortByRef = useRef<SortOption>('price');
  const sortedResults = useMemo(() => {
    const visibleItems = filterCategoryResults(
      results,
      mode === 'category' && inStockOnly
    );
    return sortMedicineResults(visibleItems, sortBy);
  }, [results, mode, inStockOnly, sortBy]);

  const hasDistanceData = useMemo(
    () =>
      sortedResults.some(
        (item) =>
          typeof item.distanceKm === 'number' && Number.isFinite(item.distanceKm)
      ),
    [sortedResults]
  );

  const runCategorySearch = useCallback(async (category: string) => {
    const reqKey = `category:${category.toLowerCase()}`;
    if (lastRequestKeyRef.current === reqKey) {
      return;
    }
    lastRequestKeyRef.current = reqKey;
    setIsLoading(true);
    clearError();
    setMode('category');
    setSortBy('price');
    setActiveCategory(category);
    setNearbyCategory(null);
    setNearbySkippedMissingCoords(0);
    setComparedMedicine(null);
    setPreviousResults(null);
    try {
      const data = await medicineService.searchByCategory(category);
      setResults(data);
      setHasSearched(true);
    } catch (error) {
      lastRequestKeyRef.current = null;
      showError(
        error instanceof Error
          ? error.message
          : 'Failed to load medicines for this category.',
        'network'
      );
    } finally {
      setIsLoading(false);
    }
  }, []);

  useEffect(() => {
    if (initialCategory) {
      void runCategorySearch(initialCategory);
    }
  }, [initialCategory, runCategorySearch]);

  const handleNameSearch = async (stockFlagOverride?: boolean) => {
    const trimmed = query.trim();
    if (!trimmed) {
      showError('Please enter a medicine name to search.', 'validation');
      return;
    }
    if (trimmed.length > 100) {
      showError(
        'Medicine search name must not exceed 100 characters.',
        'validation'
      );
      return;
    }

    const useStockOnly =
      stockFlagOverride !== undefined ? stockFlagOverride : inStockOnly;
    const reqKey = `name:${useStockOnly}:${trimmed.toLowerCase()}`;
    if (isLoading || lastRequestKeyRef.current === reqKey) {
      return;
    }

    Keyboard.dismiss();
    lastRequestKeyRef.current = reqKey;
    setIsLoading(true);
    clearError();
    setMode('name');
    setSortBy('price');
    setActiveCategory(null);
    setNearbyCategory(null);
    setNearbySkippedMissingCoords(0);
    setComparedMedicine(null);
    setPreviousResults(null);

    try {
      const data = useStockOnly
        ? await medicineService.searchAvailableByName(trimmed)
        : await medicineService.searchByName(trimmed);
      setResults(data);
      setHasSearched(true);
    } catch (error) {
      lastRequestKeyRef.current = null;
      showError(
        error instanceof Error
          ? error.message
          : 'Unable to search medicines right now.',
        'network'
      );
    } finally {
      setIsLoading(false);
    }
  };

  const handleNearbySearch = async (
    radiusOverride?: number,
    options: { reuseCachedCoords?: boolean } = {}
  ) => {
    const target = resolveNearbySearchTarget(
      query,
      activeCategory ?? nearbyCategory
    );
    if (target.kind === 'missing') {
      showError(
        'Please enter a medicine name or select a category before searching nearby pharmacies.',
        'validation'
      );
      return;
    }
    if (target.kind === 'name' && target.query.length > 100) {
      showError(
        'Medicine search name must not exceed 100 characters.',
        'validation'
      );
      return;
    }
    if (isLoading || isLocating) {
      return;
    }

    const effectiveRadius = radiusOverride ?? radiusKm;
    const cachedCoords = options.reuseCachedCoords
      ? lastCoordsRef.current
      : null;
    Keyboard.dismiss();
    clearError();

    let locationResolved = false;
    try {
      let latitude: number;
      let longitude: number;

      if (cachedCoords && isValidCoordinate(cachedCoords.latitude, cachedCoords.longitude)) {
        latitude = cachedCoords.latitude;
        longitude = cachedCoords.longitude;
      } else {
        setIsLocating(true);
        const servicesEnabled = await Location.hasServicesEnabledAsync();
        if (!servicesEnabled) {
          showError(
            'Location services are disabled. Enable GPS to find nearby pharmacies, or use ordinary search above.',
            'location'
          );
          return;
        }

        const permission = await Location.requestForegroundPermissionsAsync();
        if (permission.status !== 'granted') {
          showError(
            'Location permission was denied. You can still search medicines and compare prices above.',
            'location'
          );
          return;
        }

        const position = await Location.getCurrentPositionAsync({
          accuracy: Location.Accuracy.Balanced,
        });
        latitude = position.coords.latitude;
        longitude = position.coords.longitude;
        if (!isValidCoordinate(latitude, longitude)) {
          showError(
            'Unable to determine your current coordinates. Please try again or use ordinary search.',
            'location'
          );
          return;
        }
        lastCoordsRef.current = { latitude, longitude };
      }

      locationResolved = true;
      setIsLocating(false);
      setIsLoading(true);
      setMode('nearby');
      setSortBy('nearest');
      setRadiusKm(effectiveRadius);
      setComparedMedicine(null);
      setPreviousResults(null);

      if (target.kind === 'name') {
        setActiveCategory(null);
        setNearbyCategory(null);
        setNearbySkippedMissingCoords(0);
        lastRequestKeyRef.current = `nearby:name:${effectiveRadius}:${target.query.toLowerCase()}`;

        const data = await medicineService.searchNearbyByCoordinates(
          target.query,
          latitude,
          longitude,
          effectiveRadius
        );
        setResults(data);
        setHasSearched(true);
        return;
      }

      setActiveCategory(target.category);
      setNearbyCategory(target.category);
      lastRequestKeyRef.current = `nearby:category:${effectiveRadius}:${target.category.toLowerCase()}`;

      const categoryData = await medicineService.searchByCategory(
        target.category
      );
      const { results: nearbyResults, skippedMissingCoordinates } =
        filterAndRankNearbyCategoryResults(
          categoryData,
          latitude,
          longitude,
          effectiveRadius
        );
      setNearbySkippedMissingCoords(skippedMissingCoordinates);
      setResults(nearbyResults);
      setHasSearched(true);
    } catch (error) {
      lastRequestKeyRef.current = null;
      showError(
        error instanceof Error
          ? error.message
          : locationResolved
          ? 'Unable to find nearby pharmacies right now. You can still use ordinary search.'
          : 'Unable to access your device location. You can still use ordinary search.',
        locationResolved ? 'network' : 'location'
      );
    } finally {
      setIsLocating(false);
      setIsLoading(false);
    }
  };

  const handleComparePrices = async (medicineName: string) => {
    if (isLoading) {
      return;
    }
    const reqKey = `compare:${medicineName.trim().toLowerCase()}`;
    if (lastRequestKeyRef.current === reqKey) {
      return;
    }

    lastRequestKeyRef.current = reqKey;
    previousModeRef.current = mode;
    previousSortByRef.current = sortBy;
    setPreviousResults(results);
    setIsLoading(true);
    clearError();
    setMode('compare');
    setSortBy('price');
    setComparedMedicine(medicineName);

    try {
      const data = await medicineService.comparePrices(medicineName);
      setResults(data);
      setHasSearched(true);
    } catch (error) {
      lastRequestKeyRef.current = null;
      showError(
        error instanceof Error
          ? error.message
          : 'Unable to compare prices right now.',
        'network'
      );
    } finally {
      setIsLoading(false);
    }
  };

  const handleClearSearch = () => {
    lastRequestKeyRef.current = null;
    setQuery('');
    setMode('name');
    setSortBy('price');
    setActiveCategory(null);
    setNearbyCategory(null);
    setNearbySkippedMissingCoords(0);
    setComparedMedicine(null);
    setPreviousResults(null);
    setResults([]);
    setHasSearched(false);
    clearError();
  };

  const handleBackFromCompare = useCallback(() => {
    lastRequestKeyRef.current = null;
    setComparedMedicine(null);
    setMode(previousModeRef.current);
    setSortBy(previousSortByRef.current);
    if (previousResults) {
      setResults(previousResults);
      setPreviousResults(null);
    }
  }, [previousResults]);

  useEffect(() => {
    if (mode !== 'compare') {
      return;
    }
    const unsubscribe = navigation.addListener('beforeRemove', (event) => {
      const actionType = event.data.action.type;
      if (actionType !== 'GO_BACK' && actionType !== 'POP') {
        return;
      }
      event.preventDefault();
      handleBackFromCompare();
    });
    return unsubscribe;
  }, [navigation, mode, handleBackFromCompare]);

  const handleRefresh = async () => {
    lastRequestKeyRef.current = null;
    if (mode === 'category' && activeCategory) {
      setIsRefreshing(true);
      await runCategorySearch(activeCategory);
      setIsRefreshing(false);
      return;
    }
    if (mode === 'compare' && comparedMedicine) {
      setIsRefreshing(true);
      await handleComparePrices(comparedMedicine);
      setIsRefreshing(false);
      return;
    }
    if (mode === 'nearby' && (query.trim().length > 0 || nearbyCategory)) {
      setIsRefreshing(true);
      await handleNearbySearch(radiusKm, { reuseCachedCoords: false });
      setIsRefreshing(false);
      return;
    }
    if (query.trim().length > 0) {
      setIsRefreshing(true);
      await handleNameSearch();
      setIsRefreshing(false);
    }
  };

  return (
    <SafeAreaView style={styles.safeArea} edges={['bottom']}>
      <View style={styles.controls}>
        <View style={styles.searchRow}>
          <TextInput
            style={styles.searchInput}
            placeholder="Search medicine name (e.g. Paracetamol)"
            placeholderTextColor="#94A3B8"
            value={query}
            onChangeText={(text) => {
              setQuery(text);
              if (errorMessage) clearError();
            }}
            onSubmitEditing={() => {
              void handleNameSearch();
            }}
            returnKeyType="search"
            autoCapitalize="none"
            autoCorrect={false}
          />
          {query.length > 0 ? (
            <Pressable
              onPress={handleClearSearch}
              style={styles.clearBtn}
              accessibilityRole="button"
              accessibilityLabel="Clear search"
            >
              <Text style={styles.clearBtnText}>✕</Text>
            </Pressable>
          ) : null}
          <Pressable
            onPress={() => {
              void handleNameSearch();
            }}
            disabled={isLoading}
            style={({ pressed }) => [
              styles.searchBtn,
              isLoading && styles.disabledBtn,
              pressed && !isLoading && styles.pressedBtn,
            ]}
          >
            <Text style={styles.searchBtnText}>Search</Text>
          </Pressable>
        </View>

        <Pressable
          onPress={() => {
            void handleNearbySearch();
          }}
          disabled={isLoading || isLocating}
          style={({ pressed }) => [
            styles.nearbyBtn,
            (isLoading || isLocating) && styles.disabledBtn,
            pressed && !(isLoading || isLocating) && styles.pressedBtn,
          ]}
          accessibilityRole="button"
          accessibilityLabel="Find nearby pharmacies using your current location"
        >
          <Text style={styles.nearbyBtnText}>
            {isLocating ? 'Locating...' : 'Find Nearby Pharmacies'}
          </Text>
        </Pressable>

        <View style={styles.filterRow}>
          <View style={styles.filterLabelWrap}>
            <Text
              style={[
                styles.filterLabel,
                mode === 'nearby' && styles.filterLabelDisabled,
              ]}
            >
              In-stock only
            </Text>
            {mode === 'nearby' ? (
              <Text style={styles.filterHint}>
                Always on in nearby mode
              </Text>
            ) : null}
          </View>
          <Switch
            value={mode === 'nearby' ? true : inStockOnly}
            disabled={mode === 'nearby'}
            onValueChange={(nextVal) => {
              setInStockOnly(nextVal);
              if (mode === 'name' && query.trim().length > 0) {
                void handleNameSearch(nextVal);
              }
            }}
            accessibilityLabel={
              mode === 'nearby'
                ? 'In-stock only (always enabled in nearby search)'
                : 'Filter to in-stock medicines only'
            }
            accessibilityState={{
              checked: mode === 'nearby' ? true : inStockOnly,
              disabled: mode === 'nearby',
            }}
            trackColor={{ false: COLORS.border, true: COLORS.primaryBorder }}
            thumbColor={
              mode === 'nearby'
                ? '#94A3B8'
                : inStockOnly
                  ? COLORS.primary
                  : '#F1F5F9'
            }
          />
        </View>

        {hasSearched || mode === 'nearby' ? (
          <>
            <View style={styles.sortRow}>
              <Text style={styles.filterLabel}>Sort by</Text>
              <View style={styles.sortButtons}>
                <Pressable
                  onPress={() => setSortBy('nearest')}
                  accessibilityRole="button"
                  accessibilityState={{ selected: sortBy === 'nearest' }}
                  accessibilityLabel="Sort by nearest pharmacy first"
                  style={[
                    styles.sortChip,
                    sortBy === 'nearest' && styles.sortChipActive,
                  ]}
                >
                  <Text
                    style={[
                      styles.sortChipText,
                      sortBy === 'nearest' && styles.sortChipTextActive,
                    ]}
                  >
                    Nearest first
                  </Text>
                </Pressable>
                <Pressable
                  onPress={() => setSortBy('price')}
                  accessibilityRole="button"
                  accessibilityState={{ selected: sortBy === 'price' }}
                  accessibilityLabel="Sort by lowest price first"
                  style={[
                    styles.sortChip,
                    sortBy === 'price' && styles.sortChipActive,
                  ]}
                >
                  <Text
                    style={[
                      styles.sortChipText,
                      sortBy === 'price' && styles.sortChipTextActive,
                    ]}
                  >
                    Lowest price first
                  </Text>
                </Pressable>
              </View>
            </View>
            {sortBy === 'nearest' && !hasDistanceData && hasSearched && sortedResults.length > 0 && !isLoading && !isLocating ? (
              <View
                style={styles.sortNotice}
                accessibilityRole="alert"
              >
                <Text style={styles.sortNoticeText}>
                  Distance sorting requires your location. Tap Find Nearby Pharmacies above to sort by nearest — currently ordered by lowest price.
                </Text>
              </View>
            ) : null}
          </>
        ) : null}

        {mode === 'nearby' ? (
          <View style={styles.nearbyBanner}>
            <View style={styles.nearbyBannerTop}>
              <Text style={styles.contextText} numberOfLines={1}>
                {nearbyCategory
                  ? `Nearby within ${radiusKm} km • ${nearbyCategory}`
                  : `Nearby within ${radiusKm} km`}
              </Text>
              <Pressable
                onPress={() => {
                  if (nearbyCategory) {
                    lastRequestKeyRef.current = null;
                    void runCategorySearch(nearbyCategory);
                  } else {
                    handleClearSearch();
                  }
                }}
              >
                <Text style={styles.contextLink}>
                  {nearbyCategory ? 'All in Category' : 'General Search'}
                </Text>
              </Pressable>
            </View>
            <View style={styles.radiusRow}>
              {RADIUS_OPTIONS.map((r) => (
                <Pressable
                  key={r}
                  onPress={() => {
                    if (r !== radiusKm) {
                      void handleNearbySearch(r, { reuseCachedCoords: true });
                    }
                  }}
                  style={[
                    styles.radiusChip,
                    radiusKm === r && styles.radiusChipActive,
                  ]}
                  accessibilityRole="button"
                  accessibilityLabel={`Search within ${r} kilometers`}
                  accessibilityState={{ selected: radiusKm === r }}
                >
                  <Text
                    style={[
                      styles.radiusChipText,
                      radiusKm === r && styles.radiusChipTextActive,
                    ]}
                  >
                    {r} km
                  </Text>
                </Pressable>
              ))}
              <Pressable
                onPress={() => {
                  void handleNearbySearch(radiusKm, {
                    reuseCachedCoords: false,
                  });
                }}
                style={styles.refreshLocChip}
                accessibilityRole="button"
                accessibilityLabel="Refresh GPS location for nearby search"
              >
                <Text style={styles.refreshLocChipText}>Refresh GPS</Text>
              </Pressable>
            </View>
          </View>
        ) : null}

        {mode === 'category' && activeCategory ? (
          <View style={styles.contextBanner}>
            <Text style={styles.contextText}>
              Category: {activeCategory}
            </Text>
            <Pressable onPress={handleClearSearch}>
              <Text style={styles.contextLink}>General Search</Text>
            </Pressable>
          </View>
        ) : null}

        {mode === 'compare' && comparedMedicine ? (
          <View style={styles.compareBanner}>
            <View style={styles.compareBannerTop}>
              <Text style={styles.compareLabel}>Price Comparison</Text>
              <Pressable
                onPress={handleBackFromCompare}
                accessibilityRole="button"
                accessibilityLabel="Back to search results"
              >
                <Text style={styles.contextLink}>Back to Results</Text>
              </Pressable>
            </View>
            <Text style={styles.compareMedicineName} numberOfLines={2}>
              {comparedMedicine}
            </Text>
          </View>
        ) : null}
      </View>

      <View style={styles.body}>
        <ErrorBanner message={errorMessage} />

        {isLoading || isLocating ? (
          <View style={styles.centerState}>
            <ActivityIndicator size="large" color={COLORS.primary} />
            <Text style={styles.stateText}>
              {isLocating ? 'Getting your location...' : 'Searching pharmacies...'}
            </Text>
          </View>
        ) : (
          <FlatList
            data={sortedResults}
            keyExtractor={(item) => `${item.pharmacyId}-${item.medicineId}`}
            refreshControl={
              <RefreshControl
                refreshing={isRefreshing}
                onRefresh={() => {
                  void handleRefresh();
                }}
                colors={[COLORS.primary]}
              />
            }
            renderItem={({ item }) => (
              <MedicineResultCard
                item={item}
                onComparePrices={
                  mode === 'compare' ? undefined : handleComparePrices
                }
                onReserve={(selected) =>
                  navigation.navigate('ReservationForm', { medicine: selected })
                }
              />
            )}
            contentContainerStyle={styles.listContent}
            keyboardShouldPersistTaps="handled"
            ListEmptyComponent={
              errorMessage && errorType === 'network' ? (
                <View style={styles.emptyCard}>
                  <Text style={styles.emptyTitle}>Search Unavailable</Text>
                  <Text style={styles.emptyDesc}>
                    Could not retrieve results. Please check your connection and
                    try again.
                  </Text>
                  <View style={styles.retryWrap}>
                    <PrimaryButton
                      title="Retry"
                      variant="secondary"
                      onPress={() => {
                        void handleRefresh();
                      }}
                    />
                  </View>
                </View>
              ) : hasSearched ? (
                <View style={styles.emptyCard}>
                  <Text style={styles.emptyTitle}>No Medicines Found</Text>
                  <Text style={styles.emptyDesc}>
                    {mode === 'compare'
                      ? 'No pharmacies currently have this medicine in stock.'
                      : mode === 'nearby'
                      ? nearbyCategory && nearbySkippedMissingCoords > 0
                        ? `No in-stock ${nearbyCategory} pharmacies with valid location coordinates were found within ${radiusKm} km. Try a wider radius or view all in category.`
                        : nearbyCategory
                        ? `No in-stock ${nearbyCategory} pharmacies found within ${radiusKm} km. Try a wider radius or view all in category.`
                        : `No in-stock pharmacies found within ${radiusKm} km. Try a wider radius or ordinary search.`
                      : mode === 'category' && inStockOnly
                      ? 'No in-stock medicines found in this category. Disable the in-stock filter to view all results.'
                      : 'Try another medicine name or disable the in-stock filter.'}
                  </Text>
                </View>
              ) : (
                <View style={styles.emptyCard}>
                  <Text style={styles.emptyTitle}>Search MedFinder</Text>
                  <Text style={styles.emptyDesc}>
                    Enter a medicine name above to check availability and compare
                    prices across registered pharmacies.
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
    paddingTop: 12,
    paddingBottom: 12,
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
  clearBtn: {
    paddingHorizontal: 10,
    paddingVertical: 10,
  },
  clearBtnText: {
    fontSize: 16,
    color: COLORS.textMuted,
    fontWeight: '700',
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
  pressedBtn: {
    opacity: 0.85,
  },
  searchBtnText: {
    color: COLORS.white,
    fontSize: 14,
    fontWeight: '700',
  },
  nearbyBtn: {
    marginTop: 10,
    backgroundColor: COLORS.primaryLight,
    borderWidth: 1,
    borderColor: COLORS.primaryBorder,
    borderRadius: 10,
    paddingVertical: 10,
    alignItems: 'center',
  },
  nearbyBtnText: {
    color: COLORS.primaryDark,
    fontSize: 14,
    fontWeight: '700',
  },
  sortRow: {
    marginTop: 10,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 8,
  },
  sortButtons: {
    flexDirection: 'row',
    gap: 8,
  },
  sortChip: {
    paddingHorizontal: 10,
    paddingVertical: 6,
    borderRadius: 8,
    borderWidth: 1,
    borderColor: COLORS.border,
    backgroundColor: COLORS.background,
  },
  sortChipActive: {
    backgroundColor: COLORS.primary,
    borderColor: COLORS.primary,
  },
  sortChipText: {
    fontSize: 12,
    fontWeight: '600',
    color: COLORS.textMuted,
  },
  sortChipTextActive: {
    color: COLORS.white,
  },
  sortNotice: {
    marginTop: 8,
    backgroundColor: '#FEF3C7',
    borderWidth: 1,
    borderColor: '#FDE68A',
    borderRadius: 8,
    paddingHorizontal: 10,
    paddingVertical: 7,
  },
  sortNoticeText: {
    fontSize: 12,
    lineHeight: 17,
    color: '#92400E',
    fontWeight: '600',
  },
  nearbyBanner: {
    marginTop: 10,
    backgroundColor: COLORS.primaryLight,
    borderWidth: 1,
    borderColor: COLORS.primaryBorder,
    borderRadius: 10,
    paddingHorizontal: 12,
    paddingVertical: 9,
    gap: 8,
  },
  nearbyBannerTop: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 10,
  },
  radiusRow: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    alignItems: 'center',
    gap: 8,
  },
  refreshLocChip: {
    marginLeft: 'auto',
    paddingHorizontal: 10,
    paddingVertical: 4,
    borderRadius: 999,
    borderWidth: 1,
    borderColor: COLORS.primaryBorder,
    backgroundColor: COLORS.white,
  },
  refreshLocChipText: {
    fontSize: 12,
    fontWeight: '600',
    color: COLORS.primary,
  },
  radiusChip: {
    paddingHorizontal: 10,
    paddingVertical: 4,
    borderRadius: 999,
    borderWidth: 1,
    borderColor: COLORS.primaryBorder,
    backgroundColor: COLORS.surface,
  },
  radiusChipActive: {
    backgroundColor: COLORS.primary,
    borderColor: COLORS.primary,
  },
  radiusChipText: {
    fontSize: 12,
    fontWeight: '600',
    color: COLORS.primaryDark,
  },
  radiusChipTextActive: {
    color: COLORS.white,
  },
  filterRow: {
    marginTop: 10,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  filterLabelWrap: {
    flex: 1,
    paddingRight: 8,
  },
  filterLabel: {
    fontSize: 14,
    fontWeight: '600',
    color: COLORS.textMuted,
  },
  filterLabelDisabled: {
    color: '#94A3B8',
  },
  filterHint: {
    fontSize: 11,
    color: '#64748B',
    marginTop: 1,
  },
  contextBanner: {
    marginTop: 10,
    backgroundColor: COLORS.primaryLight,
    borderWidth: 1,
    borderColor: COLORS.primaryBorder,
    borderRadius: 10,
    paddingHorizontal: 12,
    paddingVertical: 9,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 10,
  },
  contextText: {
    flex: 1,
    fontSize: 13,
    fontWeight: '700',
    color: COLORS.primaryDark,
  },
  contextLink: {
    fontSize: 13,
    fontWeight: '700',
    color: COLORS.primary,
  },
  compareBanner: {
    marginTop: 10,
    backgroundColor: COLORS.primaryLight,
    borderWidth: 1,
    borderColor: COLORS.primaryBorder,
    borderRadius: 10,
    paddingHorizontal: 12,
    paddingVertical: 9,
    gap: 4,
  },
  compareBannerTop: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 10,
  },
  compareLabel: {
    fontSize: 11,
    fontWeight: '700',
    textTransform: 'uppercase',
    color: COLORS.textMuted,
  },
  compareMedicineName: {
    fontSize: 14,
    fontWeight: '700',
    color: COLORS.primaryDark,
    flexShrink: 1,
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
