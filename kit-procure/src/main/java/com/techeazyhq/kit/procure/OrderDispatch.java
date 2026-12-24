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

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Sends a purchase order to its supplier over one of several channels. The next channel is tried only when the last one surely did not
 * send; when that is unknown, nothing more is sent, so a supplier never gets the same order twice by two routes.
 */
public final class OrderDispatch {

    public enum Channel {
        EMAIL, WHATSAPP, SIGNED_WEBHOOK
    }

    public record Order(String orderRef, String supplierRef, String body) {
    }

    /** One channel's sender. It throws {@link NotSent} only when the order certainly did not leave. */
    public interface Sender {
        Channel channel();

        void send(Order order);
    }

    public static final class NotSent extends RuntimeException {
        public NotSent(String why) {
            super(why);
        }
    }

    public enum Outcome {
        SENT, NOT_SENT, UNKNOWN
    }

    public record Result(Outcome outcome, Channel channel, List<Channel> tried) {
    }

    private final Map<Channel, Sender> senders;
    // in memory: an order already sent, or possibly sent, is not sent again by this instance
    private final Map<String, Result> settled = new HashMap<>();

    public OrderDispatch(List<Sender> senders) {
        this.senders = senders.stream().collect(Collectors.toUnmodifiableMap(Sender::channel, s -> s));
    }

    /** {@code preferred} is the supplier's channels, best first. */
    public synchronized Result dispatch(Order order, List<Channel> preferred) {
        Result before = settled.get(order.orderRef());
        if (before != null) {
            return before;
        }
        Result result = attempt(order, preferred);
        if (result.outcome() != Outcome.NOT_SENT) {
            settled.put(order.orderRef(), result);
        }
        return result;
    }

    private Result attempt(Order order, List<Channel> preferred) {
        List<Channel> tried = new ArrayList<>();
        for (Channel channel : preferred) {
            Sender sender = senders.get(channel);
            if (sender == null) {
                continue;
            }
            tried.add(channel);
            try {
                sender.send(order);
                return new Result(Outcome.SENT, channel, List.copyOf(tried));
            } catch (NotSent e) {
                // certainly not sent: try the next channel
            } catch (RuntimeException e) {
                return new Result(Outcome.UNKNOWN, channel, List.copyOf(tried));
            }
        }
        return new Result(Outcome.NOT_SENT, null, List.copyOf(tried));
    }

    /** The signature a webhook carries: HMAC-SHA256 over the time and the body, so neither can be changed or replayed unnoticed. */
    public static String sign(byte[] secret, Instant at, String body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal((at.getEpochSecond() + "." + body).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("the signature cannot be computed", e);
        }
    }
}
