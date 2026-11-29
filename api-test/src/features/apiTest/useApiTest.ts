import { useEffect, useRef, useState } from 'react';
import { connectSpotify } from '../../session/SpotifyConnection';
import { Statistics } from '../../statistics/Statistics';
import { ApiClient, ApiError } from '../../api/ApiClient';
import { SessionStore } from '../../session/SessionStore';

// Este hook es el coordinador. La pantalla solo usa sus datos y sus acciones.
export function useApiTest() {
    const [address, setAddress] = useState('http://127.0.0.1:8888');
    const [userId, setUserId] = useState('');
    const [statistics, setStatistics] = useState<Statistics | null>(null);
    const [message, setMessage] = useState('Preparando la aplicación…');
    const [busy, setBusy] = useState(true);
    const [waitingLogin, setWaitingLogin] = useState(false);
    // useRef conserva un valor entre redibujados sin provocar otro redibujado.
    const active = useRef<AbortController | null>(null);

    useEffect(() => {
        let mounted = true;
        async function restore() {
            try {
                const saved = await SessionStore.loadAddress();
                if (!mounted) return;
                const api = new ApiClient(saved ?? 'http://127.0.0.1:8888');
                setAddress(api.baseUrl);
                const token = await SessionStore.load(api.baseUrl);
                if (!token) {
                    if (mounted) setMessage('Conecta Spotify para comenzar las pruebas.');
                    return;
                }
                const controller = new AbortController();
                active.current = controller;
                setBusy(true);
                const session = await api.session(token, controller.signal);
                if (mounted) {
                    setUserId(session.userId);
                    setMessage('Sesión recuperada al abrir la app.');
                }
            } catch (error) {
                if (mounted) setMessage(error instanceof Error ? error.message : 'No se pudo recuperar la sesión.');
            } finally {
                if (mounted) {
                    active.current = null;
                    setBusy(false);
                }
            }
        }
        void restore();
        return () => {
            mounted = false;
            active.current?.abort();
        };
    }, []);

    // Comparte el control de carga, cancelación y errores entre los botones.
    async function perform(action: (api: ApiClient, signal: AbortSignal) => Promise<void>) {
        if (busy || active.current) return;
        const controller = new AbortController();
        active.current = controller;
        setBusy(true);
        try {
            const api = new ApiClient(address);
            await SessionStore.saveAddress(api.baseUrl);
            await action(api, controller.signal);
        } catch (error) {
            if (controller.signal.aborted) {
                setMessage('Operación cancelada.');
            } else if (error instanceof ApiError) {
                if (error.status === 401) {
                    setUserId('');
                    setStatistics(null);
                    const api = new ApiClient(address);
                    await SessionStore.remove(api.baseUrl);
                }
                setMessage(`HTTP ${error.status} · ${error.message}`);
            } else {
                setMessage(error instanceof Error ? error.message : 'Error desconocido.');
            }
        } finally {
            active.current = null;
            setWaitingLogin(false);
            setBusy(false);
        }
    }

    async function tokenFor(api: ApiClient) {
        const token = await SessionStore.load(api.baseUrl);
        if (!token) throw new ApiError(401, 'Conecta Spotify primero.');
        return token;
    }

    async function connect() {
        await perform(async (api, signal) => {
            setWaitingLogin(true);
            setMessage('Autoriza Spotify. Volverás automáticamente a la app.');
            const token = await connectSpotify(api, signal);
            await SessionStore.save(api.baseUrl, token);
            const session = await api.session(token, signal);
            setUserId(session.userId);
            setStatistics(null);
            setMessage('Spotify conectado. Sesión guardada en el dispositivo.');
        });
    }

    async function restoreSession() {
        await perform(async (api, signal) => {
            const session = await api.session(await tokenFor(api), signal);
            setUserId(session.userId);
            setMessage('Sesión guardada válida.');
        });
    }

    async function loadStatistics() {
        await perform(async (api, signal) => {
            const result = await api.statistics(await tokenFor(api), signal);
            setStatistics(result);
            setMessage('Estadísticas recibidas del módulo statistics.');
        });
    }

    async function testConcurrency() {
        await perform(async (api, signal) => {
            const token = await tokenFor(api);
            // Promise.all inicia las diez consultas y espera a que terminen todas.
            const results = await Promise.all(
                Array.from({ length: 10 }, () => api.session(token, signal)),
            );
            if (new Set(results.map(result => result.userId)).size !== 1) {
                throw new Error('Las consultas devolvieron usuarios diferentes.');
            }
            setUserId(results[0].userId);
            setMessage('10 de 10 consultas simultáneas correctas para la misma cuenta.');
        });
    }

    async function forgetSession() {
        await perform(async api => {
            await SessionStore.remove(api.baseUrl);
            setUserId('');
            setStatistics(null);
            setMessage('Sesión olvidada en este dispositivo.');
        });
    }

    function changeAddress(value: string) {
        setAddress(value);
        setUserId('');
        setStatistics(null);
    }

    return {
        address, userId, statistics, message, busy, waitingLogin,
        changeAddress, connect, restoreSession, loadStatistics,
        testConcurrency, forgetSession,
        cancel: () => active.current?.abort(),
    };
}
