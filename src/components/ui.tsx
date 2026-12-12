import React from 'react';
import {
  Image, Modal, Pressable, ScrollView, StyleProp, Text, TextInput, TextStyle, View, ViewStyle, useWindowDimensions,
} from 'react-native';
import {useTheme} from '../theme';
import {Icon, IconName} from './Icon';
import {Tap} from './Tap';

/** Round contact photo, or the name's first letter when there is none. */
export function Avatar({name, uri, size = 44}: {name: string; uri?: string | null; size?: number}) {
  const t = useTheme();
  return (
    <View
      style={{
        width: size, height: size, borderRadius: size / 2, overflow: 'hidden',
        backgroundColor: t.primary + '40', alignItems: 'center', justifyContent: 'center',
      }}>
      {uri ? (
        <Image source={{uri}} style={{width: size, height: size}} resizeMode="cover" />
      ) : (
        <Text style={{color: t.text, fontSize: size * 0.42}}>{name.trim().charAt(0).toUpperCase() || '?'}</Text>
      )}
    </View>
  );
}

export function Btn({
  label, onPress, kind = 'primary', disabled, style,
}: {
  label: string; onPress: () => void; kind?: 'primary' | 'tonal' | 'text' | 'danger'; disabled?: boolean; style?: StyleProp<ViewStyle>;
}) {
  const t = useTheme();
  const bg = kind === 'primary' ? t.primary : kind === 'tonal' ? t.surfaceAlt : kind === 'danger' ? t.red : 'transparent';
  const fg = kind === 'primary' ? t.onPrimary : kind === 'danger' ? '#FFFFFF' : kind === 'text' ? t.primary : t.text;
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={label}
      disabled={disabled}
      onPress={onPress}
      style={[
        {backgroundColor: bg, borderRadius: 22, paddingHorizontal: kind === 'text' ? 10 : 18, paddingVertical: 10, opacity: disabled ? 0.4 : 1, alignItems: 'center'},
        style,
      ]}>
      <Text style={{color: fg, fontWeight: '600', fontSize: 14}}>{label}</Text>
    </Pressable>
  );
}

export function Chip({label, selected, onPress}: {label: string; selected?: boolean; onPress: () => void}) {
  const t = useTheme();
  return (
    <Pressable
      accessibilityRole="button"
      onPress={onPress}
      style={{
        borderRadius: 18, paddingHorizontal: 14, paddingVertical: 8, marginRight: 8, marginTop: 6,
        backgroundColor: selected ? t.primary : t.surfaceAlt,
      }}>
      <Text style={{color: selected ? t.onPrimary : t.text, fontSize: 13}}>{label}</Text>
    </Pressable>
  );
}

/** Dark capsule with a bright pill on the selected option. */
export function PillTabs({options, selected, onSelect}: {options: string[]; selected: number; onSelect: (i: number) => void}) {
  const t = useTheme();
  return (
    <View style={{alignItems: 'center', paddingVertical: 6}}>
      <View style={{flexDirection: 'row', backgroundColor: t.navy, borderRadius: 28, padding: 5, elevation: 4}}>
        {options.map((label, i) => (
          <Pressable
            key={label}
            accessibilityRole="tab"
            onPress={() => onSelect(i)}
            style={{backgroundColor: i === selected ? t.accent : 'transparent', borderRadius: 24, paddingHorizontal: 28, paddingVertical: 9}}>
            <Text style={{fontSize: 15, fontWeight: i === selected ? '600' : '400', color: i === selected ? t.onNavy : t.navyMuted}}>{label}</Text>
          </Pressable>
        ))}
      </View>
    </View>
  );
}

export function Row({
  left, title, subtitle, right, onPress, onLongPress, titleColor,
}: {
  left?: React.ReactNode; title: string; subtitle?: React.ReactNode; right?: React.ReactNode;
  onPress?: () => void; onLongPress?: () => void; titleColor?: string;
}) {
  const t = useTheme();
  return (
    <Pressable
      onPress={onPress}
      onLongPress={onLongPress}
      disabled={!onPress && !onLongPress}
      android_ripple={{color: t.surfaceAlt}}
      style={{flexDirection: 'row', alignItems: 'center', paddingHorizontal: 16, paddingVertical: 10, minHeight: 60}}>
      {left ? <View style={{marginRight: 14}}>{left}</View> : null}
      <View style={{flex: 1}}>
        <Text numberOfLines={1} style={{color: titleColor ?? t.text, fontSize: 16}}>{title}</Text>
        {typeof subtitle === 'string' ? (
          <Text numberOfLines={1} style={{color: t.sub, fontSize: 13, marginTop: 2}}>{subtitle}</Text>
        ) : (
          subtitle
        )}
      </View>
      {right}
    </Pressable>
  );
}

export function Section({title}: {title: string}) {
  const t = useTheme();
  return <Text style={{color: t.primary, fontSize: 12, fontWeight: '700', letterSpacing: 0.4, paddingHorizontal: 16, paddingTop: 14, paddingBottom: 2}}>{title}</Text>;
}

export function Empty({text}: {text: string}) {
  const t = useTheme();
  return (
    <View style={{padding: 32, alignItems: 'center'}}>
      <Text style={{color: t.sub, textAlign: 'center'}}>{text}</Text>
    </View>
  );
}

export function Card({children, style}: {children: React.ReactNode; style?: StyleProp<ViewStyle>}) {
  const t = useTheme();
  return <View style={[{backgroundColor: t.surfaceAlt, borderRadius: 16, padding: 16}, style]}>{children}</View>;
}

export function CardTitle({children}: {children: string}) {
  const t = useTheme();
  return <Text style={{color: t.text, fontSize: 16, fontWeight: '600', marginBottom: 4}}>{children}</Text>;
}

export function Muted({children, style}: {children: React.ReactNode; style?: StyleProp<TextStyle>}) {
  const t = useTheme();
  return <Text style={[{color: t.sub, fontSize: 13}, style]}>{children}</Text>;
}

/** Bottom sheet. */
export function Sheet({visible, onClose, children}: {visible: boolean; onClose: () => void; children: React.ReactNode}) {
  const t = useTheme();
  const {height} = useWindowDimensions();
  return (
    <Modal visible={visible} transparent animationType="slide" onRequestClose={onClose} statusBarTranslucent>
      <Pressable style={{flex: 1, backgroundColor: '#0008'}} onPress={onClose} />
      <View style={{backgroundColor: t.surface, borderTopLeftRadius: 22, borderTopRightRadius: 22, maxHeight: height * 0.88, paddingBottom: 12}}>
        <View style={{alignSelf: 'center', width: 36, height: 4, borderRadius: 2, backgroundColor: t.line, marginVertical: 10}} />
        <ScrollView keyboardShouldPersistTaps="handled" contentContainerStyle={{paddingHorizontal: 16, paddingBottom: 12}}>{children}</ScrollView>
      </View>
    </Modal>
  );
}

/** Centered dialog with up to two buttons. */
export function Dialog({
  visible, title, children, confirm, onConfirm, cancel = 'Cancel', onCancel, confirmDisabled,
}: {
  visible: boolean; title: string; children?: React.ReactNode; confirm?: string; onConfirm?: () => void;
  cancel?: string; onCancel: () => void; confirmDisabled?: boolean;
}) {
  const t = useTheme();
  return (
    <Modal visible={visible} transparent animationType="fade" onRequestClose={onCancel} statusBarTranslucent>
      <Pressable style={{flex: 1, backgroundColor: '#0008', justifyContent: 'center', padding: 28}} onPress={onCancel}>
        <Pressable style={{backgroundColor: t.surface, borderRadius: 24, padding: 22}} onPress={() => {}}>
          <Text style={{color: t.text, fontSize: 20, marginBottom: 10}}>{title}</Text>
          {children}
          <View style={{flexDirection: 'row', justifyContent: 'flex-end', marginTop: 16}}>
            <Btn kind="text" label={cancel} onPress={onCancel} />
            {confirm ? <Btn kind="text" label={confirm} onPress={onConfirm ?? onCancel} disabled={confirmDisabled} /> : null}
          </View>
        </Pressable>
      </Pressable>
    </Modal>
  );
}

/** Round icon with a caption underneath (Call / Message / History…). */
export function ActionIcon({icon, label, onPress, color, disabled}: {icon: IconName; label: string; onPress: () => void; color?: string; disabled?: boolean}) {
  const t = useTheme();
  return (
    <Tap
      accessibilityRole="button"
      accessibilityLabel={label}
      disabled={disabled}
      onPress={onPress}
      style={{alignItems: 'center', paddingHorizontal: 6, paddingVertical: 4, opacity: disabled ? 0.4 : 1, width: 76}}>
      <View style={{width: 48, height: 48, borderRadius: 24, backgroundColor: t.surface, alignItems: 'center', justifyContent: 'center', elevation: 1}}>
        <Icon name={icon} size={22} color={color ?? t.primary} />
      </View>
      <Text style={{fontSize: 12, color: t.text, textAlign: 'center', marginTop: 5}} numberOfLines={1}>{label}</Text>
    </Tap>
  );
}

/** Plain round icon button (48dp touch target). */
export function IconBtn({icon, label, onPress, color, size = 24, bg}: {icon: IconName; label: string; onPress: () => void; color?: string; size?: number; bg?: string}) {
  const t = useTheme();
  return (
    <Tap
      accessibilityRole="button"
      accessibilityLabel={label}
      onPress={onPress}
      hitSlop={6}
      style={{width: 48, height: 48, borderRadius: 24, alignItems: 'center', justifyContent: 'center', backgroundColor: bg ?? 'transparent'}}>
      <Icon name={icon} size={size} color={color ?? t.text} />
    </Tap>
  );
}

/** Rounded search field with a magnifier and a clear button. */
export function SearchBar({value, onChange, placeholder, inputRef}: {value: string; onChange: (v: string) => void; placeholder: string; inputRef?: React.Ref<TextInput>}) {
  const t = useTheme();
  return (
    <View style={{flexDirection: 'row', alignItems: 'center', marginHorizontal: 16, marginVertical: 6, paddingLeft: 14, borderRadius: 28, backgroundColor: t.surfaceAlt, height: 48}}>
      <Icon name="search" size={20} color={t.sub} />
      <TextInput
        ref={inputRef}
        value={value}
        onChangeText={onChange}
        placeholder={placeholder}
        placeholderTextColor={t.sub}
        accessibilityLabel={placeholder}
        style={{flex: 1, color: t.text, fontSize: 16, paddingHorizontal: 10}}
      />
      {value ? <IconBtn icon="close" label="Clear search" size={20} color={t.sub} onPress={() => onChange('')} /> : null}
    </View>
  );
}
