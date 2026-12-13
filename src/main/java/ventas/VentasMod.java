package ventas;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Random;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;

public class VentasMod implements ClientModInitializer {
	private static final Path ARCHIVO = FabricLoader.getInstance().getConfigDir().resolve("ventashud.txt");
	private static final long DURACION = 3500;
	private static final int[] COLORES = {0x55FF55, 0x55FFFF, 0x5599FF, 0xFF55FF, 0xFFD700};

	private double total;
	private double ultimaVenta;
	private long momentoVenta;
	private long inicioAnimacion;
	private int nivel; // 1 a 5

	@Override
	public void onInitializeClient() {
		cargar();

		ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
			double v = Lector.leer(message.getString());
			if (v > 0) vender(v);
		});

		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("ventashud", "hud"), (graphics, delta) -> {
			contador(graphics);
			animacion(graphics);
		});

		// /ventas reset  -> pone en cero
		// /ventas probar -> simula una venta de 1k (solo en tu pantalla, suma al total)
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> dispatcher.register(
				ClientCommands.literal("ventas")
						.then(ClientCommands.literal("reset").executes(c -> {
							total = 0;
							inicioAnimacion = 0;
							momentoVenta = 0;
							guardar();
							return 1;
						}))
						.then(ClientCommands.literal("probar").executes(c -> {
							vender(1000);
							return 1;
						}))));
	}

	private void vender(double cantidad) {
		double antes = total;
		total += cantidad;
		ultimaVenta = cantidad;
		momentoVenta = System.currentTimeMillis();
		guardar();

		int nuevo = (int) Math.min(5, total / 1000);
		if (nuevo > (int) Math.min(5, antes / 1000)) {
			nivel = nuevo;
			inicioAnimacion = momentoVenta;
			sonar(true);
		} else {
			sonar(false);
		}
	}

	private void sonar(boolean meta) {
		var sonidos = Minecraft.getInstance().getSoundManager();
		if (meta) {
			sonidos.play(SimpleSoundInstance.forUI(SoundEvents.PLAYER_LEVELUP, 0.8F + nivel * 0.1F, 1.0F));
		} else {
			sonidos.play(SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.2F, 0.6F));
		}
	}

	/** Cuadrito pequeno arriba a la derecha. */
	private void contador(GuiGraphicsExtractor g) {
		Font font = Minecraft.getInstance().font;
		String texto = "Vendido: $" + formato(total);
		long hace = System.currentTimeMillis() - momentoVenta;
		boolean reciente = hace < 2000;

		int ancho = font.width(texto) + 22;
		int x = g.guiWidth() - ancho - 4;
		int y = 4;

		g.fill(x, y, x + ancho, y + 16, 0x90101010);
		g.fill(x, y, x + 2, y + 16, 0xFFFFD700);
		moneda(g, x + 6, y + 4, 0xFFFFD700);
		g.text(font, texto, x + 17, y + 4, reciente ? 0xFF55FF55 : 0xFFFFFFFF, true);

		if (reciente) {
			String mas = "+$" + formato(ultimaVenta);
			int alfa = (int) (255 * Math.min(1.0, (2000 - hace) / 600.0));
			if (alfa > 8) g.text(font, mas, g.guiWidth() - font.width(mas) - 6, y + 20, (alfa << 24) | 0x55FF55, true);
		}
	}

	/** Celebracion al llegar a 1k, 2k, 3k, 4k y 5k. */
	private void animacion(GuiGraphicsExtractor g) {
		long t = System.currentTimeMillis() - inicioAnimacion;
		if (nivel == 0 || t >= DURACION) return;

		Font font = Minecraft.getInstance().font;
		int w = g.guiWidth(), h = g.guiHeight();
		int color = COLORES[nivel - 1];
		double p = t / (double) DURACION;
		double salida = Math.min(1.0, (1 - p) * 4); // se desvanece al final
		int alfa = (int) (255 * salida);
		if (alfa <= 8) return;

		// Destello en los bordes
		int brillo = (int) (110 * salida * (0.6 + 0.4 * Math.sin(t / 90.0)));
		for (int i = 0; i < 8; i++) {
			int c = ((brillo * (8 - i) / 8) << 24) | color;
			g.fill(i * 3, 0, i * 3 + 3, h, c);
			g.fill(w - i * 3 - 3, 0, w - i * 3, h, c);
		}

		// Lluvia de monedas: mas monedas en cada nivel
		Random r = new Random(inicioAnimacion);
		for (int i = 0; i < 25 * nivel; i++) {
			int x = r.nextInt(Math.max(1, w));
			double retraso = r.nextDouble() * 0.5;
			double velocidad = 1.2 + r.nextDouble();
			double avance = (p - retraso) * velocidad;
			if (avance <= 0 || avance > 1.1) continue;
			int y = (int) (avance * (h + 20)) - 10;
			int tono = i % 4 == 0 ? color : 0xFFD700;
			moneda(g, x + (int) (Math.sin(t / 200.0 + i) * 4), y, (alfa << 24) | tono);
		}

		// Texto grande con rebote, en la parte alta para no tapar la mira
		double entrada = Math.min(1.0, t / 350.0);
		double rebote = 1 + 2.7 * Math.pow(entrada - 1, 3) + 1.7 * Math.pow(entrada - 1, 2);
		float escala = (float) ((2.0 + nivel * 0.3) * rebote);

		g.pose().pushMatrix();
		g.pose().translate(w / 2.0F, h / 4.0F);
		g.pose().scale(escala);
		g.centeredText(font, "¡" + nivel + "K VENDIDOS!", 0, -4, (alfa << 24) | color);
		g.pose().popMatrix();

		String sub = nivel == 5 ? "¡¡ERES UNA LEYENDA!!" : "¡Sigue asi!";
		g.centeredText(font, sub, w / 2, h / 4 + 22, (alfa << 24) | 0xFFFFFF);
	}

	private static void moneda(GuiGraphicsExtractor g, int x, int y, int color) {
		g.fill(x + 2, y, x + 6, y + 8, color);
		g.fill(x, y + 2, x + 8, y + 6, color);
		g.fill(x + 1, y + 1, x + 7, y + 7, color);
	}

	private static String formato(double v) {
		return String.format(Locale.US, v == Math.floor(v) ? "%,.0f" : "%,.2f", v);
	}

	private void cargar() {
		try {
			if (Files.exists(ARCHIVO)) total = Double.parseDouble(Files.readString(ARCHIVO).trim());
		} catch (IOException | NumberFormatException e) {
			total = 0;
		}
	}

	private void guardar() {
		try {
			Files.writeString(ARCHIVO, Double.toString(total));
		} catch (IOException e) {
			System.err.println("[VentasHUD] No se pudo guardar el total: " + e.getMessage());
		}
	}
}
