import React from 'react';
import {Text, View} from 'react-native';
import {Btn, Card} from '../components/ui';
import {useTheme} from '../theme';

/** A missing-permission explanation with a one-tap action (grant, or open settings if blocked). */
export function PermissionCard({title, body, blocked, onPress}: {title: string; body: string; blocked: boolean; onPress: () => void}) {
  const t = useTheme();
  return (
    <Card style={{margin: 16}}>
      <Text style={{color: t.text, fontSize: 17, fontWeight: '600'}}>{title}</Text>
      <Text style={{color: t.sub, marginVertical: 8}}>{body}</Text>
      <View style={{alignItems: 'flex-start'}}>
        <Btn label={blocked ? 'Open app settings' : 'Allow access'} onPress={onPress} />
      </View>
    </Card>
  );
}
