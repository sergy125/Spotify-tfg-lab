import { AppModule } from './src/application/AppModule';

// Punto de entrada: toda la aplicación empieza en el módulo principal.
export default function App() {
    return AppModule.run();
}
