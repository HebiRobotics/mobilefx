package us.hebi.mobilefx.sampler;

import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.LicensesPage;
import us.hebi.mobilefx.controls.LicensesPage.License;

import java.util.List;

/**
 * The licenses that the sampler adds to the ones of the library. The copyright lines, notices, and texts come from the
 * jars and sources:
 * <ul>
 * <li>ChartFX and its dependencies for the Live Charts demo, and HdrHistogram for the latency check
 * <li>lottie4j, Jackson, and the animations of the Lottie page
 * <li>androidx.webkit for the web view demo and AndroidX Media3 for the video demo, which are only used on Android
 * </ul>
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
@Reachable(resources = "licenses/*.txt")
final class SamplerLicenses {

    static List<License> getAll() {
        return List.of(
                new License("ChartFX", "LGPL 3.0 or later with the LGPL 3.0 linking exception", CHART_FX,
                        read("licenses/lgpl-3.0-linking-exception.txt") + "\n\n" + read("licenses/lgpl-3.0.txt") + "\n\n" + read("licenses/gpl-3.0.txt")),
                License.fromResource("Ikonli", "Apache License 2.0", "Copyright 2015-2022 Andres Almiray", LicensesPage.class, APACHE),
                License.fromResource("Font Awesome", "SIL Open Font License 1.1, CC BY 4.0", FONT_AWESOME, SamplerLicenses.class, "licenses/ofl-1.1.txt"),
                License.fromResource("ControlsFX", "BSD 3-Clause License", CONTROLS_FX, SamplerLicenses.class, "licenses/bsd-3-clause-controlsfx.txt"),
                License.fromResource("SLF4J", "MIT License", "Copyright (c) 2004-2022 QOS.ch Sarl (Switzerland)", SamplerLicenses.class, "licenses/mit-slf4j.txt"),
                License.fromResource("lottie4j", "Apache License 2.0", "lottie4j by Frank Delporte, https://github.com/lottie4j/lottie4j", LicensesPage.class, APACHE),
                new License("Jackson", "Apache License 2.0, with parts under the MIT License, Boost 1.0 and BSD 2-Clause", JACKSON,
                        Samples.readText(LicensesPage.class, APACHE).replace("\r\n", "\n") + "\n\n" + read("licenses/mit-boost-bsd-2-clause-jackson-core.txt")),
                License.fromResource("Lottie animations", "Lottie Simple License", LOTTIE_ANIMATIONS, SamplerLicenses.class, "licenses/lottie-simple-license.txt"),
                License.fromResource("HdrHistogram", "Public Domain (CC0 1.0) / BSD 2-Clause", "Written by Gil Tene of Azul Systems, and released to the public domain.", SamplerLicenses.class, "licenses/cc0-bsd-2-clause-hdrhistogram.txt"),
                License.fromResource("androidx.webkit", "Apache License 2.0", "Copyright The Android Open Source Project", LicensesPage.class, APACHE),
                License.fromResource("AndroidX Media3", "Apache License 2.0", "Copyright The Android Open Source Project", LicensesPage.class, APACHE));
    }

    private static String read(String resource) {
        return Samples.readText(SamplerLicenses.class, resource).replace("\r\n", "\n");
    }

    private SamplerLicenses() {
    }

    private static final String APACHE = "licenses/apache-2.0.txt";

    private static final String CHART_FX = """
            Copyright GSI Helmholtzzentrum für Schwerionenforschung GmbH, Darmstadt, Germany
            Parts Copyright (c) 2016, 2017 European Organisation for Nuclear Research (CERN)

            ChartFX includes code of others, as their source headers state:

            Hexagon renderer, MIT License: Copyright (c) 2016 Linus Törnkrantz <linus@prettybyte.com>

            Schubfach, under the MIT permission notice below: Copyright 2018-2020 Raffaello Giulietti. \
            Adapted from QuickBuffers under the Apache License, Version 2.0: Copyright (C) 2019 - 2023 HEBI Robotics

            HiddenSidesPane and its skin, under the ControlsFX license (see ControlsFX): \
            Copyright (c) 2013, ControlsFX All rights reserved. Copyright (c) 2014, 2015, ControlsFX All rights reserved.

            fastutil's array lists, Apache License, Version 2.0: Copyright (C) 2002-2020 Sebastiano Vigna

            IIR filters, Apache License, Version 2.0: Copyright (c) 2009 by Vinnie Falco, \
            Copyright (c) 2016 by Bernd Porr, Copyright (c) 2019 by Ralph J. Steinhagen

            ChartLayoutAnimator and SoftKeyHashMap, GNU General Public License version 2 with the "Classpath" exception: \
            Copyright (c) 2010, 2014, Oracle and/or its affiliates. All rights reserved. \
            Copyright (c) 1998, 2018, Oracle and/or its affiliates. All rights reserved.

            Math functions, originally based on CERN's ROOT analysis framework, under ROOT's licensing terms: \
            Copyright (C) 1995-2004, Rene Brun and Fons Rademakers. All rights reserved.

            Wavelets: This software was written and is copyrighted by Ian Kaplan, Bear Products International, \
            www.bearcave.com, 2001.

            The MIT permission notice:

            Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated \
            documentation files (the "Software"), to deal in the Software without restriction, including without limitation \
            the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and \
            to permit persons to whom the Software is furnished to do so, subject to the following conditions:

            The above copyright notice and this permission notice shall be included in all copies or substantial portions \
            of the Software.

            THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO \
            THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE \
            AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF \
            CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER \
            DEALINGS IN THE SOFTWARE.""";

    private static final String FONT_AWESOME = """
            Font Awesome 4.7: Copyright Dave Gandy 2016
            Font Awesome Free 5.15.3: Copyright (c) Font Awesome
            The fonts are licensed under the SIL Open Font License 1.1, the icons under CC BY 4.0, \
            https://creativecommons.org/licenses/by/4.0/""";

    private static final String JACKSON = """
            Copyright 2007-, Tatu Saloranta (tatu.saloranta@iki.fi)

            jackson-core includes code of others, under the licenses below:

            FastDoubleParser, MIT License, with parts under Boost 1.0 and BSD 2-Clause: \
            Copyright (c) 2024 Werner Randelshofer, Switzerland

            Schubfach, MIT License: Copyright 2018-2020 Raffaello Giulietti""";

    private static final String LOTTIE_ANIMATIONS = """
            Cloud Robotics Abstract by Abdul Latif, https://lottiefiles.com/free-animation/cloud-robotics-abstract-6ivsFHfleF
            Earth Hour by Amanda, https://lottiefiles.com/free-animation/earth-hour-Gl6JLEuX1r
            Space Boy Developer by yogesh nandal, https://lottiefiles.com/free-animation/space-boy-developer-Pdu4ZmqAe5""";

    private static final String CONTROLS_FX = """
            Copyright (c) 2013, 2014, 2015, ControlsFX
            All rights reserved.""";

}
