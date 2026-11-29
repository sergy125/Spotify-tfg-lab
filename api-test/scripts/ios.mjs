// Arranca Metro y abre el iPhone por separado. Un fallo del simulador no cierra Metro.
import { spawn, execFile } from 'node:child_process';
import { promisify } from 'node:util';
import { setTimeout } from 'node:timers/promises';

const execute = promisify(execFile);
const port = 8082;
const metro = spawn(process.execPath, [
    'node_modules/expo/bin/cli', 'start', '--localhost', '--port', String(port),
], {
    stdio: 'inherit',
    // Expo anuncia 127.0.0.1. Node debe escuchar también en IPv4, no solo en ::1.
    env: { ...process.env, NODE_OPTIONS: ((process.env.NODE_OPTIONS ?? '') + ' --dns-result-order=ipv4first').trim() },
});

metro.on('exit', code => process.exit(code ?? 1));
process.on('SIGINT', () => metro.kill('SIGINT'));
process.on('SIGTERM', () => metro.kill('SIGTERM'));

async function openIPhone() {
    // Espera a que el servidor esté preparado antes de enviar el enlace al iPhone.
    let ready = false;
    for (let attempt = 0; attempt < 60; attempt++) {
        try {
            const response = await fetch(`http://127.0.0.1:${port}/status`, {
                signal: AbortSignal.timeout(1000),
            });
            ready = (await response.text()) === 'packager-status:running';
        } catch {
            // Durante el arranque todavía puede no existir el puerto.
        }
        if (ready) break;
        await setTimeout(1000);
    }
    if (!ready) throw new Error('Metro todavía no responde.');

    const { stdout } = await execute('xcrun', ['simctl', 'list', 'devices', 'available', '--json']);
    const devices = Object.values(JSON.parse(stdout).devices).flat();
    const phone = devices.find(device => device.state === 'Booted' && device.name.includes('iPhone'))
        ?? devices.find(device => device.name.includes('iPhone'));
    if (!phone) throw new Error('No hay un simulador de iPhone disponible.');
    if (phone.state !== 'Booted') {
        await execute('xcrun', ['simctl', 'boot', phone.udid]);
    }
    await execute('xcrun', ['simctl', 'bootstatus', phone.udid, '-b'], { timeout: 180000 });
    await execute('xcrun', ['simctl', 'openurl', phone.udid, `exp://127.0.0.1:${port}`], { timeout: 90000 });
}

// El error de apertura se muestra, pero el servidor sigue sirviendo el proyecto.
openIPhone().catch(error => {
    console.error('\nNo se pudo abrir el enlace automáticamente:', error.message);
    console.log(`Metro sigue activo. En Expo Go abre exp://127.0.0.1:${port}, o pulsa i en esta terminal.`);
});
