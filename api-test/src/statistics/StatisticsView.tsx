import { useState } from 'react';
import { Button, StyleSheet, Text, View } from 'react-native';
import { Period, Statistics } from './Statistics';

// Cada fila es un texto pequeño. Evita dibujar todo el historial como un único JSON enorme.
export function StatisticsView({ statistics }: { statistics: Statistics }) {
    const [period, setPeriod] = useState<Period>('shortTerm');
    const songs = Object.entries(statistics.topTracks[period]).sort(([a], [b]) => Number(a) - Number(b));
    const artists = Object.entries(statistics.topArtists[period]).sort(([a], [b]) => Number(a) - Number(b));
    const history = Object.entries(statistics.history.songsByPlayedAt)
        .sort(([a], [b]) => b.localeCompare(a));

    return (
        <View style={styles.content}>
            <Text style={styles.heading}>Tu era de Taylor Swift</Text>
            <Text selectable>{statistics.closestTaylorSwiftEra ?? 'Todavía no hay suficientes datos para calcularla.'}</Text>
            <Text>Escuchas guardadas · {history.length}</Text>
            <Text style={styles.heading}>Periodo de los tops</Text>
            <View style={styles.periods}>
                <Button title="Corto" onPress={() => setPeriod('shortTerm')} disabled={period === 'shortTerm'} />
                <Button title="Medio" onPress={() => setPeriod('mediumTerm')} disabled={period === 'mediumTerm'} />
                <Button title="Largo" onPress={() => setPeriod('longTerm')} disabled={period === 'longTerm'} />
            </View>
            <Text style={styles.heading}>Top de canciones · {songs.length}</Text>
            {songs.length === 0 && <Text>Este top todavía está vacío. Espera a que Sync lo actualice.</Text>}
            {songs.map(([position, song]) => (
                <View key={position} style={styles.row}>
                    <Text selectable>{position}. {song.nombre ?? song.id}</Text>
                    <Text selectable style={styles.detail}>{song.artistas ?? 'Artista desconocido'}</Text>
                </View>
            ))}
            <Text style={styles.heading}>Top de artistas · {artists.length}</Text>
            {artists.length === 0 && <Text>Este top todavía está vacío. Espera a que Sync lo actualice.</Text>}
            {artists.map(([position, artist]) => (
                <Text key={position} selectable style={styles.row}>{position}. {artist.nombre ?? artist.id}</Text>
            ))}
            <Text style={styles.heading}>Últimas 10 escuchas</Text>
            {history.length === 0 && <Text>Todavía no hay escuchas guardadas para esta cuenta.</Text>}
            {history.slice(0, 10).map(([playedAt, song]) => (
                <View key={playedAt} style={styles.row}>
                    <Text selectable>{song.nombre ?? song.id} · {song.artistas ?? 'Artista desconocido'}</Text>
                    <Text style={styles.detail}>{new Date(playedAt).toLocaleString()}</Text>
                </View>
            ))}
        </View>
    );
}

const styles = StyleSheet.create({
    content: { gap: 12 },
    heading: { fontSize: 17, fontWeight: '600', marginTop: 12 },
    periods: { flexDirection: 'row', justifyContent: 'space-between' },
    row: { paddingVertical: 8, borderBottomWidth: StyleSheet.hairlineWidth, borderBottomColor: '#d5deea' },
    detail: { color: '#526078', marginTop: 4 },
});
