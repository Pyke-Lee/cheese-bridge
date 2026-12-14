package kr.pyke.mixin;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.arguments.selector.EntitySelectorParser;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(EntitySelectorParser.class)
public class EntitySelectorParserMixin {
    // 한글 등 영문이 아닌 닉네임도 따옴표 없이 입력할 수 있게 한다 (따옴표 입력은 기존과 동일)
    @Redirect(method = "parseNameOrUUID", at = @At(value = "INVOKE", target = "Lcom/mojang/brigadier/StringReader;readString()Ljava/lang/String;", remap = false))
    private String cheeseBridge$readName(StringReader reader) throws CommandSyntaxException {
        if (!reader.canRead() || StringReader.isQuotedStringStart(reader.peek())) { return reader.readString(); }

        int start = reader.getCursor();
        while (reader.canRead() && (StringReader.isAllowedInUnquotedString(reader.peek()) || Character.isLetter(reader.peek()))) {
            reader.skip();
        }

        return reader.getString().substring(start, reader.getCursor());
    }
}
