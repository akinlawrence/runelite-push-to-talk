package com.example;

import com.google.gson.JsonParser;
import com.google.inject.Provides;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import javax.inject.Inject;
import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import javax.sound.sampled.TargetDataLine;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.ScriptID;
import net.runelite.api.VarClientStr;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.input.KeyManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.util.HotkeyListener;

/**
 * Hold the hotkey, speak, release. The audio is sent to a Whisper server running
 * on your own PC and the text is placed in the chatbox.
 * This plugin NEVER presses Enter. You review the text and send it yourself.
 */
@Slf4j
@PluginDescriptor(
	name = "Voice to Chatbox (quick trash talk)",
	description = "Push-to-talk speech to text using a local Whisper server. Fills the chatbox; you press Enter."
)
public class ExamplePlugin extends Plugin
{
	private static final AudioFormat FORMAT = new AudioFormat(16000f, 16, 1, true, false);
	private static final int MAX_CHAT_LENGTH = 80; // OSRS chatbox limit

	@Inject
	private Client client;

	@Inject
	private ClientThread clientThread;

	@Inject
	private KeyManager keyManager;

	@Inject
	private ExampleConfig config;

	private final HttpClient http = HttpClient.newHttpClient();
	private volatile boolean recording;

	private final HotkeyListener hotkeyListener = new HotkeyListener(() -> config.hotkey())
	{
		@Override
		public void hotkeyPressed()
		{
			startRecording();
		}

		@Override
		public void hotkeyReleased()
		{
			stopRecording();
		}
	};

	@Provides
	ExampleConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(ExampleConfig.class);
	}

	@Override
	protected void startUp()
	{
		keyManager.registerKeyListener(hotkeyListener);
	}

	@Override
	protected void shutDown()
	{
		keyManager.unregisterKeyListener(hotkeyListener);
		recording = false;
	}

	// Key handlers only flip a flag and start a thread. Nothing heavy runs on the UI thread.
	private void startRecording()
	{
		if (recording)
		{
			return;
		}

		recording = true;
		Thread session = new Thread(this::recordSession, "voice-chat-session");
		session.setDaemon(true);
		session.start();
	}

	private void stopRecording()
	{
		recording = false;
	}

	private void recordSession()
	{
		TargetDataLine mic = null;
		ByteArrayOutputStream audio = new ByteArrayOutputStream();

		try
		{
			// Play the start beep and let it finish BEFORE the mic opens,
			// so the beep is not recorded.
			beepAndWait(880, 100);
			notifyChat("Listening...");

			mic = AudioSystem.getTargetDataLine(FORMAT);
			mic.open(FORMAT);
			mic.start();

			byte[] chunk = new byte[4096];
			long stopAt = 0;
			while (true)
			{
				if (!recording && stopAt == 0)
				{
					// Keep listening 300 ms after release so the last word isn't cut off
					stopAt = System.currentTimeMillis() + 300;
				}
				if (stopAt != 0 && System.currentTimeMillis() >= stopAt)
				{
					break;
				}

				int n = mic.read(chunk, 0, chunk.length);
				if (n > 0)
				{
					audio.write(chunk, 0, n);
				}
			}

			mic.stop();
			mic.close();
			mic = null;

			beep(520, 100); // plays after the mic is closed
			notifyChat("Transcribing...");

			byte[] pcm = audio.toByteArray();
			if (pcm.length < 6400) // under 0.2 seconds
			{
				notifyChat("Recording too short.");
				return;
			}

			String text = transcribe(pcm);
			if (text.isEmpty())
			{
				notifyChat("Nothing heard.");
				return;
			}

			if (text.length() > MAX_CHAT_LENGTH)
			{
				text = text.substring(0, MAX_CHAT_LENGTH);
			}

			fillChatbox(text);
			notifyChat("Transcription ready. Press Enter to send.");
			beep(660, 100); 
		}
		catch (Exception e)
		{
			log.warn("Voice session failed. Is whisper_server.py running?", e);
			notifyChat("Voice failed. Is the Whisper server running?");
		}
		finally
		{
			recording = false;
			if (mic != null)
			{
				mic.close();
			}
		}
	}

	// Wraps the raw audio in a WAV container and sends it to the local server
	private String transcribe(byte[] pcm) throws Exception
	{
		ByteArrayOutputStream wav = new ByteArrayOutputStream();
		AudioInputStream stream = new AudioInputStream(
			new ByteArrayInputStream(pcm), FORMAT, pcm.length / FORMAT.getFrameSize());
		AudioSystem.write(stream, AudioFileFormat.Type.WAVE, wav);

		HttpRequest request = HttpRequest.newBuilder(URI.create(config.serverUrl()))
			.timeout(Duration.ofSeconds(30))
			.header("Content-Type", "audio/wav")
			.POST(HttpRequest.BodyPublishers.ofByteArray(wav.toByteArray()))
			.build();

		HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
		if (response.statusCode() != 200)
		{
			throw new IOException("Server returned " + response.statusCode() + ": " + response.body());
		}

		return new JsonParser().parse(response.body()).getAsJsonObject().get("text").getAsString().trim();
	}

	// Puts the text in the chatbox only. No Enter is sent.
	private void fillChatbox(String text)
	{
		clientThread.invoke(() ->
		{
			client.setVarcStrValue(VarClientStr.CHATBOX_TYPED_TEXT, text);
			try
			    {
				client.runScript(ScriptID.CHAT_PROMPT_INIT);
			    }
			    catch (Exception e)
			    {
				log.warn("Failed to initialize chat prompt. Are u logged in?", e);
			    }
		

		});
	}

	// Local game message, visible only to you
	private void notifyChat(String message)
	{
		clientThread.invoke(() ->
			client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", message, null));
	}

	private void beepAndWait(int hz, int ms)
	{
		beep(hz, ms);
		try
		{
			Thread.sleep(ms + 80);
		}
		catch (InterruptedException ignored)
		{
			Thread.currentThread().interrupt();
		}
	}

	private void beep(int hz, int ms)
	{
		Thread t = new Thread(() ->
		{
			try
			{
				float rate = 44100f;
				AudioFormat fmt = new AudioFormat(rate, 8, 1, true, false);
				int samples = (int) (rate * ms / 1000);
				byte[] buf = new byte[samples];
				for (int i = 0; i < samples; i++)
				{
					double fade = Math.min(1.0, Math.min(i, samples - i) / (rate * 0.01));
					buf[i] = (byte) (Math.sin(2 * Math.PI * i * hz / rate) * 60 * fade);
				}
				try (SourceDataLine out = AudioSystem.getSourceDataLine(fmt))
				{
					out.open(fmt);
					out.start();
					out.write(buf, 0, buf.length);
					out.drain();
				}
			}
			catch (Exception e)
			{
				log.debug("Beep failed", e);
			}
		}, "voice-chat-beep");
		t.setDaemon(true);
		t.start();
	}
}
