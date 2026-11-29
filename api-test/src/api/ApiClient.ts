import { Statistics } from '../statistics/Statistics';

// Estos tipos describen las respuestas JSON que devuelve ApiModule en Java.
export type LoginStart = { loginId: string; authorizationUrl: string };
export type LoginResult = { status: 'pending' | 'connected' | 'denied' | 'failed'; token?: string };
export type UserSession = { userId: string };

export class ApiError extends Error {
    readonly status: number;

    constructor(status: number, message: string) {
        super(message);
        this.status = status;
    }
}

// Este módulo solo conoce HTTP. No dibuja pantallas ni guarda contraseñas.
export class ApiClient {
    readonly baseUrl: string;

    constructor(address: string) {
        const url = new URL(address.trim());
        if (!['http:', 'https:'].includes(url.protocol) || !url.hostname ||
            url.username || url.password || url.search || url.hash ||
            (url.pathname !== '' && url.pathname !== '/')) {
            throw new Error('Usa una dirección como http://127.0.0.1:8888');
        }
        this.baseUrl = url.origin;
    }

    startLogin(signal?: AbortSignal) {
        return this.request<LoginStart>('/auth/login', 'POST', undefined, signal);
    }

    loginResult(loginId: string, signal?: AbortSignal) {
        return this.request<LoginResult>(`/auth/result?loginId=${encodeURIComponent(loginId)}`, 'GET', undefined, signal);
    }

    session(token: string, signal?: AbortSignal) {
        return this.request<UserSession>('/session', 'GET', token, signal);
    }

    statistics(token: string, signal?: AbortSignal) {
        return this.request<Statistics>('/statistics', 'GET', token, signal);
    }

    private async request<T>(path: string, method: string, token?: string, signal?: AbortSignal): Promise<T> {
        // Cada consulta tiene un tiempo máximo y también puede cancelarse desde la pantalla.
        const controller = new AbortController();
        const cancel = () => controller.abort();
        signal?.addEventListener('abort', cancel);
        if (signal?.aborted) controller.abort();
        const timeout = setTimeout(cancel, 40000);
        try {
            const response = await fetch(this.baseUrl + path, {
                method,
                headers: {
                    Accept: 'application/json',
                    ...(token ? { Authorization: `Bearer ${token}` } : {}),
                },
                signal: controller.signal,
            });
            const body = await response.json();
            if (!response.ok) {
                throw new ApiError(response.status, body.error ?? 'La API rechazó la consulta.');
            }
            return body as T;
        } finally {
            clearTimeout(timeout);
            signal?.removeEventListener('abort', cancel);
        }
    }
}
