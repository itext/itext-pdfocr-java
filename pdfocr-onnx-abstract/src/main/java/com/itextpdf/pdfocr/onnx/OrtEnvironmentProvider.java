/*
    This file is part of the iText (R) project.
    Copyright (c) 1998-2026 Apryse Group NV
    Authors: Apryse Software.

    This program is offered under a commercial and under the AGPL license.
    For commercial licensing, contact us at https://itextpdf.com/sales.  For AGPL licensing, see below.

    AGPL licensing:
    This program is free software: you can redistribute it and/or modify
    it under the terms of the GNU Affero General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    (at your option) any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU Affero General Public License for more details.

    You should have received a copy of the GNU Affero General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package com.itextpdf.pdfocr.onnx;

import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import com.itextpdf.commons.utils.MessageFormatUtil;
import com.itextpdf.pdfocr.onnx.logs.PdfOcrOnnxLogMessageConstant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * ONNX Runtime environment provider which also manages ONNX Runtime telemetry of pdfOCR.
 *
 * <p>
 * ONNX Runtime collects telemetry by default. PdfOCR disables it by default.
 * This can be adjusted via {@link #setTelemetryEnabled(boolean)} before the first OCR engine is created.
 * If {@code ORT_DISABLE_TELEMETRY} environment variable is set, pdfOCR does not change the telemetry state
 * and leaves the variable to ONNX Runtime.
 *
 * <p>
 * Since telemetry is disabled via API after ONNX Runtime environment is created, ONNX Runtime may emit
 * some initial events (e.g. process information) on environment creation, before the API can be called.
 * On Linux and macOS, set {@code ORT_DISABLE_TELEMETRY=1} before the process starts to avoid sending initial events.
 * On Windows, {@code ORT_DISABLE_TELEMETRY} is ignored by ONNX Runtime, so setting it does not disable telemetry.
 * Keep the variable unset to let pdfOCR disable telemetry via the API. Initial events may still be recorded and sent.
 */
public final class OrtEnvironmentProvider {
    private static final Logger LOGGER = LoggerFactory.getLogger(OrtEnvironmentProvider.class);

    /**
     * Name of the environment variable, which is read by ONNX Runtime on its environment creation.
     */
    private static final String ORT_DISABLE_TELEMETRY = "ORT_DISABLE_TELEMETRY";

    private static volatile boolean isTelemetryEnabled = false;
    private static volatile boolean isTelemetryConfigured = false;

    private OrtEnvironmentProvider() {
        // Private constructor will prevent the instantiation of this class directly.
    }

    /**
     * Manages ONNX Runtime telemetry which is applied once per process,
     * so it should be set before the first OCR engine is created.
     *
     * <p>
     * Once telemetry is configured, the call is ignored and a warning is logged. The setting has no effect if
     * {@code ORT_DISABLE_TELEMETRY} environment variable is set: pdfOCR leaves telemetry to ONNX Runtime,
     * so telemetry may stay disabled even when {@code true} is passed.
     *
     * @param enableTelemetry {@code true} to send telemetry on ONNX Runtime usage, {@code false} to disable it
     */
    public static void setTelemetryEnabled(boolean enableTelemetry) {
        // Not atomic with the check in getEnvironment(): a call that races with the creation of the first predictor
        // may be neither applied nor reported. This is accepted, because the setting is expected to be configured once
        // at startup, before any OCR engine is created, and the failure direction is safe (telemetry stays disabled).
        if (isTelemetryConfigured) {
            LOGGER.warn(PdfOcrOnnxLogMessageConstant.ORT_TELEMETRY_IS_CONFIGURED);
            return;
        }
        OrtEnvironmentProvider.isTelemetryEnabled = enableTelemetry;
    }

    /**
     * Gets ONNX Runtime environment and applies telemetry setting to it after the native environment is created.
     *
     * @return {@link OrtEnvironment} ONNX Runtime environment
     */
    static OrtEnvironment getEnvironment() {
        final OrtEnvironment environment = OrtEnvironment.getEnvironment();

        if (!isTelemetryConfigured) {
            final String value = System.getenv(ORT_DISABLE_TELEMETRY);
            if (value == null) {
                try {
                    environment.setTelemetry(OrtEnvironmentProvider.isTelemetryEnabled);
                } catch (OrtException e) {
                    LOGGER.warn(MessageFormatUtil.format(
                            PdfOcrOnnxLogMessageConstant.FAILED_TO_CONFIGURE_ORT_TELEMETRY, e.getMessage()));
                }
            }
            isTelemetryConfigured = true;
        }

        return environment;
    }
}
