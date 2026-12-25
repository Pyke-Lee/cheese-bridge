package kr.pyke.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import kr.pyke.CheeseBridge;
import kr.pyke.config.CheeseBridgeConfig;
import kr.pyke.integration.BridgeDataState;
import kr.pyke.integration.BridgeIntegration;
import kr.pyke.integration.DonationEvent;
import kr.pyke.integration.LinkCheckCollector;
import kr.pyke.network.payload.s2c.S2C_AuthUrlPayload;
import kr.pyke.network.payload.s2c.S2C_FinalTokenPayload;
import kr.pyke.type.MESSAGE_TYPE;
import kr.pyke.type.PLATFORM;
import kr.pyke.util.DonationLogger;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
//? if >=1.21.11 {
/*import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.PermissionLevel;
*///?}
//? if >=26.4 {
/*import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.server.permissions.PermissionCheck;
*///?}

import java.util.Collection;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;

public class DonationCommand {
    private DonationCommand() { }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext context, Commands.CommandSelection selection) {
        dispatcher.register(Commands.literal("후원")
            .requires(gameMaster())
            .then(Commands.argument("targets", EntityArgument.players())
                .then(Commands.literal("치지직").then(donationAmount(ctx -> PLATFORM.CHZZK)))
                .then(Commands.literal("숲").then(donationAmount(ctx -> PLATFORM.SOOP)))
                // 기존 "치지직" / "숲" (따옴표) 입력 호환
                .then(Commands.argument("platform", stringArgument())
                    .then(donationAmount(ctx -> StringArgumentType.getString(ctx, "platform").equals("숲") ? PLATFORM.SOOP : PLATFORM.CHZZK))
                )
            )
        );

        dispatcher.register(Commands.literal("후원연동")
            .then(Commands.literal("치지직").executes(ctx -> executeConnect(ctx.getSource(), PLATFORM.CHZZK)))
            .then(Commands.literal("숲").executes(ctx -> executeConnect(ctx.getSource(), PLATFORM.SOOP)))
            // 기존 "치지직" / "숲" (따옴표) 입력 호환
            .then(Commands.argument("platform", stringArgument())
                .executes(DonationCommand::executeIntegrationConnect)
            )
        );

        dispatcher.register(Commands.literal("연동확인")
            .requires(gameMaster())
            .executes(DonationCommand::executeLinkCheck)
        );
    }

    // 26.4 부터 명령어 트리가 코덱으로 직렬화되어, 권한 검사와 인자 타입에 마인크래프트 쪽 클래스를 써야 한다
    // (Brigadier 타입이나 람다를 그대로 넘기면 컴파일은 되지만 월드 로드 시 크래시)
    private static Predicate<CommandSourceStack> gameMaster() {
        //? if >=26.4 {
        /*return Commands.hasPermission(new PermissionCheck.Require(new Permission.HasCommandLevel(PermissionLevel.byId(2))));
        *///?} else if >=1.21.11 {
        /*return source -> source.permissions().hasPermission(new Permission.HasCommandLevel(PermissionLevel.byId(2)));
        *///?} else {
        return source -> source.hasPermission(2);
        //?}
    }

    private static ArgumentType<String> stringArgument() {
        //? if >=26.4 {
        /*return StringArgument.string();
        *///?} else {
        return StringArgumentType.string();
        //?}
    }

    private static ArgumentType<Integer> amountArgument() {
        //? if >=26.4 {
        /*return IntegerArgument.integer(0);
        *///?} else {
        return IntegerArgumentType.integer(0);
        //?}
    }

    private static RequiredArgumentBuilder<CommandSourceStack, Integer> donationAmount(Function<CommandContext<CommandSourceStack>, PLATFORM> platform) {
        return Commands.argument("donationAmount", amountArgument())
            .executes(ctx -> executeManualDonation(ctx, platform.apply(ctx)));
    }

    private static int executeManualDonation(CommandContext<CommandSourceStack> ctx, PLATFORM platformTag) {
        try {
            Collection<ServerPlayer> targets = EntityArgument.getPlayers(ctx, "targets");
            int amount = IntegerArgumentType.getInteger(ctx, "donationAmount");

            CommandSourceStack source = ctx.getSource();
            ServerPlayer player = source.getPlayerOrException();
            String managerName = player.getName().getString();

            for (ServerPlayer target : targets) {
                String targetName = target.getDisplayName().getString();

                source.getServer().execute(() -> {
                    DonationLogger.logDonationManager(targetName, String.valueOf(amount), managerName);
                    BridgeIntegration.triggerDonation(target, new DonationEvent("운영자", String.valueOf(amount), "수동 지급", platformTag));
                    MESSAGE_TYPE.PERSONAL.send(player, String.format("§7%s§f님에게 §e%s(%s)§f 보상을 수동 지급했습니다.", targetName, amount, platformTag));
                });
            }

            return 1;
        }
        catch (Exception e) {
            return 0;
        }
    }

    private static int executeIntegrationConnect(CommandContext<CommandSourceStack> ctx) {
        String arg = StringArgumentType.getString(ctx, "platform");
        PLATFORM platform = arg.equals("숲") ? PLATFORM.SOOP : (arg.equals("치지직") ? PLATFORM.CHZZK : null);

        if (platform == null) {
            ctx.getSource().sendFailure(Component.literal("사용법: /후원연동 <치지직/숲>"));
            return 0;
        }

        return executeConnect(ctx.getSource(), platform);
    }

    private static int executeConnect(CommandSourceStack source, PLATFORM platform) {
        try {
            ServerPlayer player = source.getPlayerOrException();
            BridgeDataState state = BridgeDataState.getServerState(source.getServer());
            BridgeDataState.TokenInfo token = state.getToken(player.getUUID(), platform);

            if (token != null) {
                S2C_FinalTokenPayload.send(player, new S2C_FinalTokenPayload(token.accessToken(), platform.name()));
            }
            else {
                String url = authPlatform(platform);
                S2C_AuthUrlPayload.send(player, new S2C_AuthUrlPayload(url, platform.name()));
            }
            return 1;
        }
        catch (Exception e) {
            CheeseBridge.LOGGER.error("명령어 실행 중 오류: ", e);
            return 0;
        }
    }

    public static String authPlatform(PLATFORM platform) {
        if (platform == PLATFORM.CHZZK) {
            String authState = UUID.randomUUID().toString();
            return String.format("https://chzzk.naver.com/account-interlock?clientId=%s&redirectUri=%s&state=%s",
                CheeseBridgeConfig.DATA.chzzk.clientID, "http://localhost:8080/callback", authState);
        }
        else {
            return String.format("https://openapi.sooplive.com/auth/code?client_id=%s&redirect_uri=%s&response_type=code",
                CheeseBridgeConfig.DATA.soop.clientID, "http://localhost:8080/callback");
        }
    }

    private static int executeLinkCheck(CommandContext<CommandSourceStack> ctx) {
        try {
            ServerPlayer player = ctx.getSource().getPlayerOrException();
            LinkCheckCollector.start(ctx.getSource().getServer(), player);
            return 1;
        }
        catch (Exception e) {
            CheeseBridge.LOGGER.error("연동확인 명령어 실행 중 오류: ", e);
            return 0;
        }
    }
}