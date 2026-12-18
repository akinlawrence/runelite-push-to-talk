package com.example;

import java.awt.event.KeyEvent;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.Keybind;

@ConfigGroup("voicechat")
public interface ExampleConfig extends Config
{
	@ConfigItem(
		keyName = "hotkey",
		name = "Push-to-talk shit key",
		description = "Hold to record, release to transcribe"
	)
	default Keybind hotkey()
	{
		return new Keybind(KeyEvent.VK_F9, 0);
	}

	@ConfigItem(
		keyName = "serverUrl",
		name = "Whisper server URL",
		description = "Local server started with whisper_server.py"
	)
	default String serverUrl()
	{
		return "http://127.0.0.1:8765/transcribe";
	}
}
