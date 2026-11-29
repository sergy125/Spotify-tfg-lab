import * as SecureStore from 'expo-secure-store';

// SecureStore usa el almacén protegido de iOS. Nunca mostramos el token en pantalla.
// La dirección forma parte de la clave para no mezclar sesiones de servidores distintos.
function key(server: string) {
    return 'api-test.' + Array.from(server, character => character.charCodeAt(0).toString(16)).join('-');
}

export const SessionStore = {
    load(server: string) {
        return SecureStore.getItemAsync(key(server));
    },
    save(server: string, token: string) {
        return SecureStore.setItemAsync(key(server), token);
    },
    remove(server: string) {
        return SecureStore.deleteItemAsync(key(server));
    },
    loadAddress() {
        return SecureStore.getItemAsync('api-test.address');
    },
    saveAddress(address: string) {
        return SecureStore.setItemAsync('api-test.address', address);
    },
};
