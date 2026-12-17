package ru.ccfit.nsu.navigator.analystservice.analyzer;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public final class ChannelDecoder {

    private ChannelDecoder() {
    }

    public static double[] decode(
            byte[] data,
            int valueType,
            double scale,
            long stepCount
    ) {
        if (data == null || data.length == 0) {
            throw new IllegalArgumentException("Channel data is empty");
        }

        if (!Double.isFinite(scale) || scale == 0) {
            throw new IllegalArgumentException("Invalid channel scale: " + scale);
        }

        int elementSize = switch (valueType) {
            case 1, 2 -> Byte.BYTES;
            case 3, 4 -> Short.BYTES;
            case 5, 6, 7 -> Integer.BYTES;
            case 8, 9, 10 -> Long.BYTES;
            default -> throw new IllegalArgumentException(
                    "Unsupported channel value type: " + valueType
            );
        };

        if (data.length % elementSize != 0 || data.length / elementSize != stepCount) {
            throw new IllegalArgumentException("Channel data length does not match step count");
        }

        ByteBuffer buffer = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);

        double[] values = new double[data.length / elementSize];

        for (int i = 0; i < values.length; i++) {
            double raw = switch (valueType) {
                case 1 -> buffer.get();
                case 2 -> Byte.toUnsignedInt(buffer.get());
                case 3 -> buffer.getShort();
                case 4 -> Short.toUnsignedInt(buffer.getShort());
                case 5 -> buffer.getInt();
                case 6 -> Integer.toUnsignedLong(buffer.getInt());
                case 7 -> buffer.getFloat();
                case 8 -> buffer.getDouble();
                case 9 -> buffer.getLong();
                case 10 -> unsignedLongToDouble(buffer.getLong());
                default -> throw new IllegalStateException(
                        "Unsupported channel value type: " + valueType
                );
            };

            values[i] = raw / scale;

            if (!Double.isFinite(values[i])) {
                throw new IllegalArgumentException("Invalid channel value at index " + i);
            }
        }

        return values;
    }

    private static double unsignedLongToDouble(long value) {
        return value >= 0 ? (double) value : (double) (value & Long.MAX_VALUE) + 0x1.0p63;
    }
}