import { ApiTestScreen } from '../features/apiTest/ApiTestScreen';

// Selecciona la pantalla inicial. Aquí se conectan los módulos de la app.
export const AppModule = {
    run() {
        return <ApiTestScreen />;
    },
};
