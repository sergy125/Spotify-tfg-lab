// Solo describimos los campos que se presentan en la pantalla de pruebas.
// El backend puede enviar más campos de cada canción sin afectar a esta vista.
export type Song = { id: string; nombre?: string; artistas?: string; album?: string };
export type Artist = { id: string; nombre?: string };
export type Period = 'shortTerm' | 'mediumTerm' | 'longTerm';

export type Statistics = {
    history: { songsByPlayedAt: Record<string, Song> };
    topTracks: Record<Period, Record<string, Song>>;
    topArtists: Record<Period, Record<string, Artist>>;
    closestTaylorSwiftEra?: string | null;
};
