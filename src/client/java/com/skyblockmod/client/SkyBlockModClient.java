package com.skyblockmod.client;

import net.fabricmc.api.ClientModInitializer;

public class SkyBlockModClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		 com.skyblockmod.nexus.Nexus.register();
	}
}