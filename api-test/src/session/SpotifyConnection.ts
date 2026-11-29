import * as WebBrowser from 'expo-web-browser';
import { ApiClient } from '../api/ApiClient';

// El navegador y la espera del backend funcionan a la vez.
// Cuando Spotify confirma la conexión, cerramos Safari y devolvemos el token a la app.
export async function connectSpotify(api: ApiClient, signal: AbortSignal): Promise<string> {
    const login = await api.startLogin(signal);
    let browserOpen = true;
    let browserError: unknown;
    const browser = WebBrowser.openBrowserAsync(login.authorizationUrl).then(
        () => { browserOpen = false; },
        error => { browserOpen = false; browserError = error; },
    );
    try {
        const deadline = Date.now() + 10 * 60 * 1000;
        while (Date.now() < deadline) {
            if (signal.aborted) throw new Error('Operación cancelada.');
            if (browserError) throw browserError;
            const result = await api.loginResult(login.loginId, signal);
            if (result.status === 'connected') {
                if (!result.token) throw new Error('La API no devolvió el token de sesión.');
                return result.token;
            }
            if (result.status !== 'pending') {
                throw new Error(`Conexión terminada con estado ${result.status}. Vuelve a conectar.`);
            }
            // La interfaz sigue respondiendo mientras esperamos dos segundos.
            await new Promise(resolve => setTimeout(resolve, 2000));
        }
        throw new Error('La conexión ha caducado. Vuelve a intentarlo.');
    } finally {
        if (browserOpen) await WebBrowser.dismissBrowser();
        await browser;
    }
}
