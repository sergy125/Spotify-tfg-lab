import { ActivityIndicator, Button, ScrollView, StyleSheet, Text, TextInput, View } from 'react-native';
import { StatusBar } from 'expo-status-bar';
import { StatisticsView } from '../../statistics/StatisticsView';
import { useApiTest } from './useApiTest';

// La interfaz no hace peticiones: cada botón llama al coordinador useApiTest.
export function ApiTestScreen() {
    const model = useApiTest();
    return (
        <ScrollView style={styles.page} contentContainerStyle={styles.content} keyboardShouldPersistTaps="handled">
            <StatusBar style="dark" />
            <Text style={styles.title}>API Test</Text>
            <Text style={styles.subtitle}>Pruebas del backend de Spotify</Text>

            <View style={styles.card}>
                <Text style={styles.heading}>Servidor</Text>
                <TextInput
                    style={styles.input}
                    value={model.address}
                    onChangeText={model.changeAddress}
                    editable={!model.busy}
                    autoCapitalize="none"
                    autoCorrect={false}
                    keyboardType="url"
                    accessibilityLabel="Dirección de la API"
                />
                <Text style={styles.help}>En el simulador, 127.0.0.1 apunta a tu Mac. Arranca ApiMain antes de probar.</Text>
            </View>

            <View style={styles.card}>
                <Text style={styles.heading}>1 · Conectar Spotify</Text>
                <Text style={styles.help}>Autoriza la cuenta en Spotify. La app volverá automáticamente al terminar.</Text>
                <Button title="Conectar Spotify" onPress={() => void model.connect()} disabled={model.busy} />
                {model.waitingLogin && <Button title="Cancelar conexión" onPress={model.cancel} color="#a12b2b" />}
            </View>

            <View style={styles.card}>
                <Text style={styles.heading}>2 · Sesión y concurrencia</Text>
                <Button title="Comprobar sesión guardada" onPress={() => void model.restoreSession()} disabled={model.busy} />
                <Button title="Probar 10 consultas simultáneas" onPress={() => void model.testConcurrency()} disabled={model.busy} />
                <Button title="Olvidar sesión" onPress={() => void model.forgetSession()} disabled={model.busy} color="#a12b2b" />
                {model.userId !== '' && <Text selectable>Usuario · {model.userId}</Text>}
            </View>

            <View style={styles.card}>
                <Text style={styles.heading}>3 · Estadísticas</Text>
                <Button title="Consultar estadísticas" onPress={() => void model.loadStatistics()} disabled={model.busy} />
                <Text style={styles.help}>Sync debe haber actualizado la cuenta para que haya datos.</Text>
                {model.statistics && <StatisticsView statistics={model.statistics} />}
            </View>

            <View style={styles.card}>
                <Text style={styles.heading}>Resultado</Text>
                {model.busy && <ActivityIndicator />}
                <Text selectable accessibilityLiveRegion="polite">{model.message}</Text>
            </View>
        </ScrollView>
    );
}

const styles = StyleSheet.create({
    page: { flex: 1, backgroundColor: '#eef3f8' },
    content: { padding: 20, paddingTop: 65, paddingBottom: 45, gap: 16 },
    title: { fontSize: 34, fontWeight: '700', color: '#16253b' },
    subtitle: { fontSize: 16, color: '#526078', marginBottom: 8 },
    card: { backgroundColor: '#fff', padding: 18, borderRadius: 16, gap: 12 },
    heading: { fontSize: 19, fontWeight: '600', color: '#16253b' },
    help: { color: '#526078', lineHeight: 20 },
    input: { borderWidth: 1, borderColor: '#b6c5d8', padding: 12, borderRadius: 8, fontSize: 16 },
});
