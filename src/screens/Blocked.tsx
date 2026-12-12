import React, {useCallback, useEffect, useState} from 'react';
import {FlatList, Text, View} from 'react-native';
import {Btn, Empty, Muted, Row} from '../components/ui';
import {BlockedEntry, Native} from '../native';
import {useNeedsDefault} from '../needsDefault';
import {formatNumber} from '../logic/dial';
import {toast} from '../toast';
import {useTheme} from '../theme';

export function BlockedScreen() {
  const t = useTheme();
  const needs = useNeedsDefault();
  const [list, setList] = useState<BlockedEntry[] | null>(null);
  const [can, setCan] = useState(true);

  const load = useCallback(async () => {
    setCan(await Native.canBlock().catch(() => false));
    setList(await Native.blocked().catch(() => []));
  }, []);
  useEffect(() => {
    load();
  }, [load]);

  return (
    <View style={{flex: 1}}>
      {!can ? (
        <View style={{padding: 16}}>
          <Muted>Only the default phone app can see and change blocked numbers.</Muted>
          <View style={{alignItems: 'flex-start', marginTop: 8}}>
            <Btn label="Make default" onPress={() => needs.run(load)} />
          </View>
        </View>
      ) : list && list.length === 0 ? (
        <Empty text="No blocked numbers" />
      ) : (
        <FlatList
          data={list ?? []}
          keyExtractor={b => String(b.id)}
          renderItem={({item}) => (
            <Row
              title={formatNumber(item.number)}
              right={
                <Btn
                  kind="text"
                  label="Unblock"
                  onPress={async () => {
                    toast((await Native.unblock(item.number)) ? 'Unblocked' : "Couldn't unblock");
                    load();
                  }}
                />
              }
            />
          )}
        />
      )}
      <Text style={{color: t.sub, fontSize: 12, textAlign: 'center', padding: 12}}>Blocked numbers are shared with the system, so other phone apps see them too.</Text>
      {needs.dialog}
    </View>
  );
}
