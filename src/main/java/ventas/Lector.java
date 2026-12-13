package ventas;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Saca la cantidad de dinero de un mensaje de venta del servidor. */
public final class Lector {
	// La frase debe ir al inicio (con o sin etiqueta tipo [Tienda]) para no contar el chat de otros jugadores.
	private static final Pattern VENTA = Pattern.compile(
			"^\\W*(?:\\[[^\\]]*\\]\\s*|(?:tienda|shop|sell|venta|ventas|economy|economia)\\s*[»>:|\\-]+\\s*)?"
			+ "(?:has vendido|haz vendido|vendiste|you sold|you have sold|you've sold)\\b",
			Pattern.CASE_INSENSITIVE);

	private static final String NUM = "(\\d+(?:[.,]\\d+)*)\\s?([kKmM](?![a-zA-Z]))?";
	// Por orden de preferencia: con $, despues de "por/for", con k o m.
	private static final Pattern[] PATRONES = {
			Pattern.compile("\\$\\s?" + NUM),
			Pattern.compile(NUM + "\\s?\\$"),
			Pattern.compile("\\b(?:por|for)\\s+" + NUM, Pattern.CASE_INSENSITIVE),
			Pattern.compile("(\\d+(?:[.,]\\d+)*)([kKmM])(?![a-zA-Z])"),
	};
	private static final Pattern CUALQUIERA = Pattern.compile(NUM);

	/** Devuelve la cantidad vendida, o 0 si el mensaje no es una venta. */
	public static double leer(String mensaje) {
		String limpio = mensaje.replaceAll("§.", "").trim();
		if (!VENTA.matcher(limpio).find()) return 0;
		for (Pattern p : PATRONES) {
			Matcher m = p.matcher(limpio);
			if (m.find()) return valor(m.group(1), m.group(2));
		}
		double ultimo = 0;
		Matcher m = CUALQUIERA.matcher(limpio);
		while (m.find()) ultimo = valor(m.group(1), m.group(2));
		return ultimo;
	}

	private static double valor(String numero, String sufijo) {
		int punto = numero.lastIndexOf('.'), coma = numero.lastIndexOf(',');
		String n;
		if (punto >= 0 && coma >= 0) {
			// El ultimo separador es el decimal.
			n = punto > coma ? numero.replace(",", "") : numero.replace(".", "").replace(',', '.');
		} else if (sufijo == null && numero.matches("\\d{1,3}(?:[.,]\\d{3})+")) {
			n = numero.replace(".", "").replace(",", "");
		} else {
			n = numero.replace(',', '.');
		}
		double v = Double.parseDouble(n);
		if (sufijo != null) v *= sufijo.equalsIgnoreCase("k") ? 1_000 : 1_000_000;
		return v;
	}
}
