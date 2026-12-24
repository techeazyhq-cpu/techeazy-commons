/*
 * Copyright 2026 Vasantha Kumar
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * @author Vasantha Kumar <vasantha.kumar@hotmail.com>
 */

package com.techeazyhq.kit.procure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class OrderDispatchTest {

    private final List<String> sent = new ArrayList<>();
    private final OrderDispatch.Order order = new OrderDispatch.Order("po-1", "s-1", "{}");

    private OrderDispatch.Sender sender(OrderDispatch.Channel channel, RuntimeException failure) {
        return new OrderDispatch.Sender() {
            @Override
            public OrderDispatch.Channel channel() {
                return channel;
            }

            @Override
            public void send(OrderDispatch.Order o) {
                if (failure != null) {
                    throw failure;
                }
                sent.add(channel + ":" + o.orderRef());
            }
        };
    }

    @Test
    void eachChannelDeliversAndAnOrderGoesOnce() {
        for (OrderDispatch.Channel channel : OrderDispatch.Channel.values()) {
            OrderDispatch dispatch = new OrderDispatch(List.of(sender(channel, null)));
            dispatch.dispatch(order, List.of(channel));
            assertEquals(OrderDispatch.Outcome.SENT, dispatch.dispatch(order, List.of(channel)).outcome());
        }
        assertEquals(3, sent.size());
    }

    @Test
    void theNextChannelIsTriedOnlyWhenNothingLeft() {
        OrderDispatch fallback = new OrderDispatch(List.of(
                sender(OrderDispatch.Channel.EMAIL, new OrderDispatch.NotSent("refused")),
                sender(OrderDispatch.Channel.WHATSAPP, null)));
        assertEquals(OrderDispatch.Channel.WHATSAPP, fallback
                .dispatch(order, List.of(OrderDispatch.Channel.EMAIL, OrderDispatch.Channel.WHATSAPP)).channel());

        sent.clear();
        OrderDispatch unsure = new OrderDispatch(List.of(
                sender(OrderDispatch.Channel.EMAIL, new IllegalStateException("timed out")),
                sender(OrderDispatch.Channel.WHATSAPP, null)));
        assertEquals(OrderDispatch.Outcome.UNKNOWN, unsure
                .dispatch(order, List.of(OrderDispatch.Channel.EMAIL, OrderDispatch.Channel.WHATSAPP)).outcome());
        assertEquals(List.of(), sent);
    }

    @Test
    void anOrderThatDidNotLeaveCanBeTriedAgain() {
        OrderDispatch dispatch = new OrderDispatch(List.of(sender(OrderDispatch.Channel.EMAIL, new OrderDispatch.NotSent("down"))));

        assertEquals(OrderDispatch.Outcome.NOT_SENT, dispatch.dispatch(order, List.of(OrderDispatch.Channel.EMAIL)).outcome());
        assertEquals(OrderDispatch.Outcome.NOT_SENT, dispatch.dispatch(order, List.of(OrderDispatch.Channel.EMAIL)).outcome());
    }

    @Test
    void theSignatureCoversTheTimeAndTheBody() {
        byte[] secret = "k".repeat(32).getBytes();
        Instant at = Instant.parse("2026-12-01T10:00:00Z");

        assertNotEquals(OrderDispatch.sign(secret, at, "{}"), OrderDispatch.sign(secret, at.plusSeconds(1), "{}"));
        assertNotEquals(OrderDispatch.sign(secret, at, "{}"), OrderDispatch.sign(secret, at, "{ }"));
    }
}
