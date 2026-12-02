package com.example.pcmod.client;

import com.example.pcmod.Net;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

public class PcModClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(Net.OpenComputer.TYPE,
            (payload, ctx) -> ctx.client().setScreenAndShow(new ComputerScreen(payload)));
    }
}
