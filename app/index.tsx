import { StatusBar } from "expo-status-bar";
import { useEffect, useMemo, useRef, useState } from "react";
import {
  Alert,
  PermissionsAndroid,
  Platform,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  View,
} from "react-native";
import { SafeAreaView } from "react-native-safe-area-context";

import { useColorScheme } from "@/hooks/use-color-scheme";
import { useThemeColor } from "@/hooks/use-theme-color";
import {
  ensureAlarmAudible,
  hasNotificationPolicyAccess,
  requestNotificationPolicyAccess,
  startStrobe,
  stopStrobe,
} from "@/modules/alarm-strobe";
import {
  addAudioSpikeListener,
  type AudioSpikeEvent,
  startAudioSampling,
  stopAudioSampling,
} from "@/modules/audio-sampling";
import {
  isIgnoringBatteryOptimizations,
  requestIgnoreBatteryOptimizations,
} from "@/modules/battery-optimization";

const THRESHOLDS = [0.35, 0.5, 0.65, 0.8];
const SAMPLE_RATES = [8000, 16000, 22050, 44100];

type NumberRef = { current: number };
type TimeoutId = ReturnType<typeof setTimeout> | null;
type TimeoutSetter = (id: TimeoutId) => void;
type TimeoutGetter = () => TimeoutId;

function stopStrobeAndClear(setTimeoutId: TimeoutSetter) {
  stopStrobe().catch(() => undefined);
  setTimeoutId(null);
}

function scheduleStrobeStop(
  getTimeoutId: TimeoutGetter,
  setTimeoutId: TimeoutSetter,
) {
  const existing = getTimeoutId();
  if (existing) {
    clearTimeout(existing);
  }

  const nextId = setTimeout(stopStrobeAndClear, 1400, setTimeoutId);
  setTimeoutId(nextId);
}

function handleSpikeEvent(
  event: AudioSpikeEvent,
  setLastSpike: React.Dispatch<React.SetStateAction<number | null>>,
  setSpikeCount: React.Dispatch<React.SetStateAction<number>>,
  lastTriggerRef: NumberRef,
  scheduleStop: () => void,
) {
  setLastSpike(event.peak);
  setSpikeCount((count) => count + 1);

  const now = Date.now();
  if (now - lastTriggerRef.current < 3000) return;
  lastTriggerRef.current = now;

  ensureAlarmAudible().catch(() => undefined);
  startStrobe({ intervalMs: 120, durationMs: 1200 }).catch(() => undefined);
  scheduleStop();
}

async function requestMicrophonePermission() {
  const granted = await PermissionsAndroid.request(
    PermissionsAndroid.PERMISSIONS.RECORD_AUDIO,
    {
      title: "Microphone access",
      message:
        "Findr needs microphone access to detect sound spikes and alert you.",
      buttonNegative: "Not now",
      buttonPositive: "Allow",
    },
  );

  return granted === PermissionsAndroid.RESULTS.GRANTED;
}

function useAndroidStatus(isAndroid: boolean) {
  const [batteryIgnored, setBatteryIgnored] = useState<boolean | null>(null);
  const [policyAccess, setPolicyAccess] = useState<boolean | null>(null);

  useEffect(() => {
    if (!isAndroid) return;

    const run = async () => {
      try {
        const ignoring = await isIgnoringBatteryOptimizations();
        setBatteryIgnored(ignoring);
      } catch {
        setBatteryIgnored(false);
      }

      try {
        const access = await hasNotificationPolicyAccess();
        setPolicyAccess(access);
      } catch {
        setPolicyAccess(false);
      }
    };

    run();
  }, [isAndroid]);

  const requestBattery = async () => {
    if (!isAndroid) return;
    const granted = await requestIgnoreBatteryOptimizations();
    setBatteryIgnored(granted);
  };

  const requestPolicy = async () => {
    if (!isAndroid) return;
    const granted = await requestNotificationPolicyAccess();
    setPolicyAccess(granted);
  };

  return { batteryIgnored, policyAccess, requestBattery, requestPolicy };
}

function useSpikeTracking(isAndroid: boolean) {
  const [lastSpike, setLastSpike] = useState<number | null>(null);
  const [spikeCount, setSpikeCount] = useState(0);
  const lastTriggerRef = useRef(0);

  useEffect(() => {
    if (!isAndroid) return;

    let timeoutId: TimeoutId = null;
    const getTimeoutId = () => timeoutId;
    const setTimeoutId = (id: TimeoutId) => {
      timeoutId = id;
    };
    const scheduleStop = () => scheduleStrobeStop(getTimeoutId, setTimeoutId);

    const subscription = addAudioSpikeListener((event) =>
      handleSpikeEvent(
        event,
        setLastSpike,
        setSpikeCount,
        lastTriggerRef,
        scheduleStop,
      ),
    );

    return () => {
      subscription.remove();
      const existing = getTimeoutId();
      if (existing) {
        clearTimeout(existing);
      }
    };
  }, [isAndroid]);

  return { lastSpike, spikeCount };
}

function useListeningControl(
  isAndroid: boolean,
  options: { threshold: number; sampleRate: number },
) {
  const [listening, setListening] = useState(false);

  const toggleListening = async () => {
    if (!isAndroid) return;

    if (listening) {
      await stopAudioSampling();
      setListening(false);
      return;
    }

    const allowed = await requestMicrophonePermission();
    if (!allowed) {
      Alert.alert(
        "Microphone permission required",
        "Enable microphone access to start listening for spikes.",
      );
      return;
    }

    try {
      await startAudioSampling(options);
      setListening(true);
    } catch {
      setListening(false);
      Alert.alert(
        "Audio setup failed",
        "Unable to start the microphone. Try a different sample rate or restart the app.",
      );
    }
  };

  return { listening, toggleListening };
}

function useStrobeControl(isAndroid: boolean) {
  const [strobeRunning, setStrobeRunning] = useState(false);

  const toggleStrobe = async () => {
    if (!isAndroid) return;

    if (strobeRunning) {
      await stopStrobe();
      setStrobeRunning(false);
      return;
    }

    const started = await startStrobe({ intervalMs: 120, durationMs: 4000 });
    setStrobeRunning(started);

    if (started) {
      setTimeout(() => setStrobeRunning(false), 4200);
    }
  };

  return { strobeRunning, toggleStrobe };
}

export default function HomeScreen() {
  const scheme = useColorScheme() ?? "light";

  const background = useThemeColor({}, "background");
  const surface = useThemeColor({}, "surface");
  const surfaceElevated = useThemeColor({}, "surfaceElevated");
  const border = useThemeColor({}, "border");
  const text = useThemeColor({}, "text");
  const muted = useThemeColor({}, "subtleText");
  const tint = useThemeColor({}, "tint");
  const success = useThemeColor({}, "success");
  const warning = useThemeColor({}, "warning");
  const danger = useThemeColor({}, "danger");
  const gradientStart = useThemeColor({}, "gradientStart");
  const gradientEnd = useThemeColor({}, "gradientEnd");

  const [threshold, setThreshold] = useState(0.65);
  const [sampleRate, setSampleRate] = useState(16000);

  const isAndroid = Platform.OS === "android";

  const { batteryIgnored, policyAccess, requestBattery, requestPolicy } =
    useAndroidStatus(isAndroid);
  const { lastSpike, spikeCount } = useSpikeTracking(isAndroid);
  const { listening, toggleListening } = useListeningControl(isAndroid, {
    threshold,
    sampleRate,
  });
  const { strobeRunning, toggleStrobe } = useStrobeControl(isAndroid);

  const spikeLabel = useMemo(() => {
    if (lastSpike === null) return "Waiting";
    return `${lastSpike.toFixed(2)} peak`;
  }, [lastSpike]);

  const handleAlarmAudible = async () => {
    if (!isAndroid) return;
    await ensureAlarmAudible();
  };

  return (
    <SafeAreaView style={[styles.safeArea, { backgroundColor: background }]}>
      <StatusBar style={scheme === "dark" ? "light" : "dark"} />
      <ScrollView
        contentContainerStyle={styles.container}
        showsVerticalScrollIndicator={false}
      >
        <HeroSection
          background={surface}
          glowStart={gradientStart}
          glowEnd={gradientEnd}
          textColor={text}
          muted={muted}
          isAndroid={isAndroid}
          listening={listening}
          batteryIgnored={batteryIgnored}
          success={success}
          warning={warning}
          danger={danger}
        />

        <QuickActionsSection
          surface={surfaceElevated}
          textColor={text}
          muted={muted}
          listening={listening}
          strobeRunning={strobeRunning}
          isAndroid={isAndroid}
          tint={tint}
          warning={warning}
          success={success}
          danger={danger}
          onToggleListening={toggleListening}
          onToggleStrobe={toggleStrobe}
          onAlarmAudible={handleAlarmAudible}
        />

        <DetectionTuningSection
          surface={surfaceElevated}
          textColor={text}
          muted={muted}
          tint={tint}
          border={border}
          threshold={threshold}
          sampleRate={sampleRate}
          onThresholdChange={setThreshold}
          onSampleRateChange={setSampleRate}
        />

        <RecentSpikesSection
          surface={surfaceElevated}
          statSurface={surface}
          textColor={text}
          muted={muted}
          spikeLabel={spikeLabel}
          spikeCount={spikeCount}
          tint={tint}
          success={success}
        />

        <PowerAccessSection
          surface={surfaceElevated}
          textColor={text}
          muted={muted}
          tint={tint}
          success={success}
          warning={warning}
          isAndroid={isAndroid}
          batteryIgnored={batteryIgnored}
          policyAccess={policyAccess}
          onRequestBattery={requestBattery}
          onRequestPolicy={requestPolicy}
        />

        {!isAndroid && (
          <AndroidNotice border={border} textColor={text} muted={muted} />
        )}
      </ScrollView>
    </SafeAreaView>
  );
}

type HeroSectionProps = Readonly<{
  background: string;
  glowStart: string;
  glowEnd: string;
  textColor: string;
  muted: string;
  isAndroid: boolean;
  listening: boolean;
  batteryIgnored: boolean | null;
  success: string;
  warning: string;
  danger: string;
}>;

type QuickActionsSectionProps = Readonly<{
  surface: string;
  textColor: string;
  muted: string;
  listening: boolean;
  strobeRunning: boolean;
  isAndroid: boolean;
  tint: string;
  warning: string;
  success: string;
  danger: string;
  onToggleListening: () => void | Promise<void>;
  onToggleStrobe: () => void | Promise<void>;
  onAlarmAudible: () => void | Promise<void>;
}>;

type DetectionTuningSectionProps = Readonly<{
  surface: string;
  textColor: string;
  muted: string;
  tint: string;
  border: string;
  threshold: number;
  sampleRate: number;
  onThresholdChange: (value: number) => void;
  onSampleRateChange: (value: number) => void;
}>;

type RecentSpikesSectionProps = Readonly<{
  surface: string;
  statSurface: string;
  textColor: string;
  muted: string;
  spikeLabel: string;
  spikeCount: number;
  tint: string;
  success: string;
}>;

type PowerAccessSectionProps = Readonly<{
  surface: string;
  textColor: string;
  muted: string;
  tint: string;
  success: string;
  warning: string;
  isAndroid: boolean;
  batteryIgnored: boolean | null;
  policyAccess: boolean | null;
  onRequestBattery: () => void | Promise<void>;
  onRequestPolicy: () => void | Promise<void>;
}>;

type AndroidNoticeProps = Readonly<{
  border: string;
  textColor: string;
  muted: string;
}>;

function HeroSection({
  background,
  glowStart,
  glowEnd,
  textColor,
  muted,
  isAndroid,
  listening,
  batteryIgnored,
  success,
  warning,
  danger,
}: HeroSectionProps) {
  const batteryLabel =
    batteryIgnored === null
      ? "Checking"
      : batteryIgnored
        ? "Optimized"
        : "Restricted";

  return (
    <View style={styles.heroWrap}>
      <View
        style={[
          styles.heroGlow,
          {
            backgroundColor: glowStart,
            shadowColor: glowEnd,
          },
        ]}
      />
      <View style={[styles.heroCard, { backgroundColor: background }]}>
        <Text style={[styles.title, { color: textColor }]}>Findr</Text>
        <Text style={[styles.subtitle, { color: muted }]}>
          Smart audio spike detection for locating your essentials faster.
        </Text>
        <View style={styles.heroRow}>
          <StatusPill
            label="Service"
            value={isAndroid ? "Active" : "Unavailable"}
            color={isAndroid ? success : warning}
          />
          <StatusPill
            label="Listening"
            value={listening ? "On" : "Off"}
            color={listening ? success : danger}
          />
          <StatusPill
            label="Battery"
            value={batteryLabel}
            color={batteryIgnored ? success : warning}
          />
        </View>
      </View>
    </View>
  );
}

function QuickActionsSection({
  surface,
  textColor,
  muted,
  listening,
  strobeRunning,
  isAndroid,
  tint,
  warning,
  success,
  danger,
  onToggleListening,
  onToggleStrobe,
  onAlarmAudible,
}: QuickActionsSectionProps) {
  return (
    <View style={[styles.card, { backgroundColor: surface }]}>
      <Text style={[styles.cardTitle, { color: textColor }]}>
        Quick Actions
      </Text>
      <Text style={[styles.cardSubtitle, { color: muted }]}>
        Start listening, test the strobe, and keep alarms audible.
      </Text>
      <View style={styles.actionRow}>
        <ActionButton
          label={listening ? "Stop Listening" : "Start Listening"}
          helper={listening ? "Sampling active" : "Awaiting spikes"}
          color={listening ? danger : tint}
          onPress={onToggleListening}
          disabled={!isAndroid}
        />
        <ActionButton
          label={strobeRunning ? "Stop Strobe" : "Test Strobe"}
          helper="Flash for 4s"
          color={warning}
          onPress={onToggleStrobe}
          disabled={!isAndroid}
        />
        <ActionButton
          label="Alarm Audible"
          helper="Boost volume"
          color={success}
          onPress={onAlarmAudible}
          disabled={!isAndroid}
        />
      </View>
    </View>
  );
}

function DetectionTuningSection({
  surface,
  textColor,
  muted,
  tint,
  border,
  threshold,
  sampleRate,
  onThresholdChange,
  onSampleRateChange,
}: DetectionTuningSectionProps) {
  return (
    <View style={[styles.card, { backgroundColor: surface }]}>
      <Text style={[styles.cardTitle, { color: textColor }]}>
        Detection Tuning
      </Text>
      <Text style={[styles.cardSubtitle, { color: muted }]}>
        Adjust threshold and sample rate to balance sensitivity and stability.
      </Text>

      <View style={styles.pillGroup}>
        <Text style={[styles.pillLabel, { color: muted }]}>Threshold</Text>
        <View style={styles.pillRow}>
          {THRESHOLDS.map((value) => (
            <SelectPill
              key={`threshold-${value}`}
              label={`${value}`}
              selected={value === threshold}
              onPress={() => onThresholdChange(value)}
              highlight={tint}
              border={border}
              textColor={textColor}
            />
          ))}
        </View>
      </View>

      <View style={styles.pillGroup}>
        <Text style={[styles.pillLabel, { color: muted }]}>Sample rate</Text>
        <View style={styles.pillRow}>
          {SAMPLE_RATES.map((rate) => (
            <SelectPill
              key={`rate-${rate}`}
              label={`${rate / 1000} kHz`}
              selected={rate === sampleRate}
              onPress={() => onSampleRateChange(rate)}
              highlight={tint}
              border={border}
              textColor={textColor}
            />
          ))}
        </View>
      </View>
    </View>
  );
}

function RecentSpikesSection({
  surface,
  statSurface,
  textColor,
  muted,
  spikeLabel,
  spikeCount,
  tint,
  success,
}: RecentSpikesSectionProps) {
  return (
    <View style={[styles.card, { backgroundColor: surface }]}>
      <Text style={[styles.cardTitle, { color: textColor }]}>
        Recent Spikes
      </Text>
      <Text style={[styles.cardSubtitle, { color: muted }]}>
        Monitor recent spikes detected by the microphone sampler.
      </Text>
      <View style={styles.statRow}>
        <StatCard
          label="Last spike"
          value={spikeLabel}
          accent={tint}
          background={statSurface}
          textColor={textColor}
          muted={muted}
        />
        <StatCard
          label="Spike count"
          value={`${spikeCount}`}
          accent={success}
          background={statSurface}
          textColor={textColor}
          muted={muted}
        />
      </View>
    </View>
  );
}

function PowerAccessSection({
  surface,
  textColor,
  muted,
  tint,
  success,
  warning,
  isAndroid,
  batteryIgnored,
  policyAccess,
  onRequestBattery,
  onRequestPolicy,
}: PowerAccessSectionProps) {
  return (
    <View style={[styles.card, { backgroundColor: surface }]}>
      <Text style={[styles.cardTitle, { color: textColor }]}>
        Power & Access
      </Text>
      <Text style={[styles.cardSubtitle, { color: muted }]}>
        Keep Findr running smoothly with the right Android permissions.
      </Text>
      <View style={styles.actionRow}>
        <ActionButton
          label="Ignore Battery Optimization"
          helper={
            batteryIgnored ? "Already allowed" : "Recommended for stability"
          }
          color={batteryIgnored ? success : tint}
          onPress={onRequestBattery}
          disabled={!isAndroid || batteryIgnored === true}
        />
        <ActionButton
          label="Notification Access"
          helper={policyAccess ? "Access granted" : "Enable DND override"}
          color={policyAccess ? success : warning}
          onPress={onRequestPolicy}
          disabled={!isAndroid || policyAccess === true}
        />
      </View>
    </View>
  );
}

function AndroidNotice({ border, textColor, muted }: AndroidNoticeProps) {
  return (
    <View style={[styles.noticeCard, { borderColor: border }]}>
      <Text style={[styles.noticeTitle, { color: textColor }]}>
        Android only
      </Text>
      <Text style={[styles.noticeText, { color: muted }]}>
        The audio sampler, strobe, and background service run on Android. Use an
        Android device or emulator to test these features.
      </Text>
    </View>
  );
}

type StatusPillProps = Readonly<{
  label: string;
  value: string;
  color: string;
}>;

type ActionButtonProps = Readonly<{
  label: string;
  helper: string;
  color: string;
  onPress: () => void | Promise<void>;
  disabled?: boolean;
}>;

type SelectPillProps = Readonly<{
  label: string;
  selected: boolean;
  onPress: () => void;
  highlight: string;
  border: string;
  textColor: string;
}>;

type StatCardProps = Readonly<{
  label: string;
  value: string;
  accent: string;
  background: string;
  textColor: string;
  muted: string;
}>;

function StatusPill({ label, value, color }: StatusPillProps) {
  return (
    <View style={[styles.statusPill, { borderColor: color }]}>
      <Text style={[styles.statusLabel, { color }]}>{label}</Text>
      <Text style={[styles.statusValue, { color }]}>{value}</Text>
    </View>
  );
}

function ActionButton({
  label,
  helper,
  color,
  onPress,
  disabled,
}: ActionButtonProps) {
  return (
    <Pressable
      onPress={onPress}
      disabled={disabled}
      style={({ pressed }) => [
        styles.actionButton,
        {
          borderColor: color,
          opacity: disabled ? 0.5 : pressed ? 0.85 : 1,
        },
      ]}
    >
      <Text style={[styles.actionTitle, { color }]}>{label}</Text>
      <Text style={[styles.actionHelper, { color }]}>{helper}</Text>
    </Pressable>
  );
}

function SelectPill({
  label,
  selected,
  onPress,
  highlight,
  border,
  textColor,
}: SelectPillProps) {
  return (
    <Pressable
      onPress={onPress}
      style={({ pressed }) => [
        styles.selectPill,
        {
          borderColor: selected ? highlight : border,
          backgroundColor: selected ? highlight : "transparent",
          opacity: pressed ? 0.85 : 1,
        },
      ]}
    >
      <Text
        style={[
          styles.selectPillText,
          { color: selected ? "#FFFFFF" : textColor },
        ]}
      >
        {label}
      </Text>
    </Pressable>
  );
}

function StatCard({
  label,
  value,
  accent,
  background,
  textColor,
  muted,
}: StatCardProps) {
  return (
    <View style={[styles.statCard, { backgroundColor: background }]}>
      <View style={[styles.statAccent, { backgroundColor: accent }]} />
      <Text style={[styles.statLabel, { color: muted }]}>{label}</Text>
      <Text style={[styles.statValue, { color: textColor }]}>{value}</Text>
    </View>
  );
}

const styles = StyleSheet.create({
  safeArea: {
    flex: 1,
  },
  container: {
    padding: 20,
    paddingBottom: 48,
    gap: 18,
  },
  heroWrap: {
    position: "relative",
  },
  heroGlow: {
    position: "absolute",
    top: -30,
    left: 20,
    right: 20,
    height: 180,
    borderRadius: 32,
    opacity: 0.22,
    shadowOpacity: 0.6,
    shadowRadius: 30,
  },
  heroCard: {
    borderRadius: 28,
    padding: 22,
    gap: 12,
    shadowOpacity: 0.12,
    shadowRadius: 20,
    elevation: 4,
  },
  title: {
    fontSize: 34,
    fontWeight: "700",
    letterSpacing: 0.3,
  },
  subtitle: {
    fontSize: 15,
    lineHeight: 22,
  },
  heroRow: {
    flexDirection: "row",
    flexWrap: "wrap",
    gap: 10,
  },
  statusPill: {
    borderWidth: 1,
    borderRadius: 14,
    paddingVertical: 8,
    paddingHorizontal: 12,
    minWidth: 94,
    alignItems: "center",
    gap: 2,
  },
  statusLabel: {
    fontSize: 11,
    textTransform: "uppercase",
    letterSpacing: 0.8,
  },
  statusValue: {
    fontSize: 14,
    fontWeight: "600",
  },
  card: {
    borderRadius: 24,
    padding: 20,
    gap: 12,
    shadowOpacity: 0.08,
    shadowRadius: 12,
    elevation: 2,
  },
  cardTitle: {
    fontSize: 18,
    fontWeight: "600",
  },
  cardSubtitle: {
    fontSize: 13,
    lineHeight: 18,
  },
  actionRow: {
    flexDirection: "row",
    flexWrap: "wrap",
    gap: 12,
  },
  actionButton: {
    borderWidth: 1,
    borderRadius: 18,
    paddingVertical: 14,
    paddingHorizontal: 16,
    gap: 4,
    minWidth: 160,
    flexGrow: 1,
  },
  actionTitle: {
    fontSize: 15,
    fontWeight: "600",
  },
  actionHelper: {
    fontSize: 12,
  },
  pillGroup: {
    gap: 10,
  },
  pillLabel: {
    fontSize: 12,
    textTransform: "uppercase",
    letterSpacing: 0.8,
  },
  pillRow: {
    flexDirection: "row",
    flexWrap: "wrap",
    gap: 10,
  },
  selectPill: {
    borderWidth: 1,
    borderRadius: 999,
    paddingVertical: 8,
    paddingHorizontal: 14,
  },
  selectPillText: {
    fontSize: 13,
    fontWeight: "600",
  },
  statRow: {
    flexDirection: "row",
    gap: 12,
    flexWrap: "wrap",
  },
  statCard: {
    borderRadius: 18,
    padding: 16,
    gap: 8,
    flexGrow: 1,
    minWidth: 150,
  },
  statAccent: {
    width: 38,
    height: 4,
    borderRadius: 4,
  },
  statLabel: {
    fontSize: 12,
    textTransform: "uppercase",
    letterSpacing: 0.7,
  },
  statValue: {
    fontSize: 18,
    fontWeight: "600",
  },
  noticeCard: {
    borderRadius: 18,
    borderWidth: 1,
    padding: 18,
    gap: 6,
  },
  noticeTitle: {
    fontSize: 15,
    fontWeight: "600",
  },
  noticeText: {
    fontSize: 13,
    lineHeight: 18,
  },
});
