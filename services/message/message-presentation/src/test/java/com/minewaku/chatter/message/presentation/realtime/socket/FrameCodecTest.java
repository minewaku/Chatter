package com.minewaku.chatter.message.presentation.realtime.socket;

import static org.assertj.core.api.Assertions.assertThat;

import com.minewaku.chatter.message.presentation.realtime.socket.FrameCodec.ClientFrame;
import com.minewaku.chatter.message.presentation.realtime.socket.FrameCodec.ClientOp;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class FrameCodecTest {

    private final FrameCodec codec = new FrameCodec(JsonMapper.builder().build());

    @Test
    void readsTheFramesAClientMaySend() {
        assertThat(codec.read("{\"op\":\"IDENTIFY\",\"d\":{\"token\":\"abc\"}}"))
                .contains(new ClientFrame(ClientOp.IDENTIFY, "abc"));
        assertThat(codec.read("{\"op\":\"HEARTBEAT\",\"d\":{}}")).contains(new ClientFrame(ClientOp.HEARTBEAT, null));
        assertThat(codec.read("{\"op\":\"HEARTBEAT\"}")).contains(new ClientFrame(ClientOp.HEARTBEAT, null));
    }

    @Test
    void refusesAnythingElse() {
        for (String text : List.of(
                "",
                "not json",
                "[]",
                "{}",
                "{\"op\":1}",
                "{\"op\":\"HELLO\"}",
                "{\"op\":\"DISPATCH\",\"t\":\"MESSAGE_CREATE\",\"d\":{}}",
                "{\"op\":\"IDENTIFY\"}",
                "{\"op\":\"IDENTIFY\",\"d\":{\"token\":\"\"}}",
                "{\"op\":\"IDENTIFY\",\"d\":{\"token\":42}}")) {
            assertThat(codec.read(text)).as(text).isEmpty();
        }
    }

    @Test
    void writesFramesWithStringIds() {
        assertThat(codec.hello(30000)).isEqualTo("{\"op\":\"HELLO\",\"d\":{\"heartbeatInterval\":30000}}");
        assertThat(codec.ready(7, List.of(101L, 102L)))
                .isEqualTo("{\"op\":\"READY\",\"d\":{\"userId\":\"7\",\"guildIds\":[\"101\",\"102\"]}}");
        assertThat(codec.heartbeatAck()).isEqualTo("{\"op\":\"HEARTBEAT_ACK\",\"d\":{}}");
        assertThat(codec.dispatch("MESSAGE_DELETE", "{\"messageId\":\"1\"}"))
                .isEqualTo("{\"op\":\"DISPATCH\",\"t\":\"MESSAGE_DELETE\",\"d\":{\"messageId\":\"1\"}}");
    }
}
