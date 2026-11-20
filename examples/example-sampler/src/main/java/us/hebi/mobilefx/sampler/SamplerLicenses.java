package us.hebi.mobilefx.sampler;

import us.hebi.graalvm.reachability.annotations.Reachable;
import us.hebi.mobilefx.controls.LicensesPage;
import us.hebi.mobilefx.controls.LicensesPage.License;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * The licenses the sampler adds to the library's: ChartFX, which the Module app's chart uses, and what it brings
 * along, and androidx.webkit of the web view demo and AndroidX Media3 of the video demo on Android, with the copyright
 * lines, notices and texts that their jars and sources ship
 *
 * @author Florian Enner
 * @since 20 Nov 2026
 */
@Reachable(resources = "licenses/*.txt")
final class SamplerLicenses {

    static List<License> chartFx() {
        return List.of(
                new License("ChartFX", "LGPL 3.0 or later with the LGPL 3.0 linking exception", CHART_FX,
                        read("licenses/lgpl-3.0-linking-exception.txt") + "\n\n" + read("licenses/lgpl-3.0.txt") + "\n\n" + read("licenses/gpl-3.0.txt")),
                License.fromResource("Ikonli", "Apache License 2.0", "Copyright 2015-2022 Andres Almiray", LicensesPage.class, APACHE),
                License.fromResource("Font Awesome", "SIL Open Font License 1.1, CC BY 4.0", FONT_AWESOME, SamplerLicenses.class, "licenses/ofl-1.1.txt"),
                License.fromResource("JTransforms", "BSD 2-Clause License", "Copyright (c) 2007 onward, Piotr Wendykier\nAll rights reserved.", SamplerLicenses.class, "licenses/bsd-2-clause.txt"),
                License.fromResource("JLargeArrays", "BSD 2-Clause License", "Copyright (C) 2013 onward University of Warsaw, ICM\nAll rights reserved.", SamplerLicenses.class, "licenses/bsd-2-clause.txt"),
                License.fromResource("Apache Commons Math", "Apache License 2.0", COMMONS_MATH, SamplerLicenses.class, "licenses/commons-math3.txt"),
                License.fromResource("Apache Commons Lang", "Apache License 2.0", COMMONS_LANG, LicensesPage.class, APACHE),
                License.fromResource("ControlsFX", "BSD 3-Clause License", CONTROLS_FX, SamplerLicenses.class, "licenses/bsd-3-clause-controlsfx.txt"),
                License.fromResource("PNGJ", "Apache License 2.0", PNGJ, LicensesPage.class, APACHE),
                License.fromResource("HdrHistogram", "Public Domain, per Creative Commons CC0", null, SamplerLicenses.class, "licenses/hdrhistogram.txt"),
                License.fromResource("SLF4J", "MIT License", "Copyright (c) 2004-2022 QOS.ch Sarl (Switzerland)", SamplerLicenses.class, "licenses/mit-slf4j.txt"),
                License.fromResource("JetBrains Annotations", "Apache License 2.0", "Copyright 2000-2021 JetBrains s.r.o.", LicensesPage.class, APACHE),
                License.fromResource("androidx.webkit", "Apache License 2.0", "Copyright The Android Open Source Project", LicensesPage.class, APACHE),
                License.fromResource("AndroidX Media3", "Apache License 2.0", "Copyright The Android Open Source Project", LicensesPage.class, APACHE));
    }

    private static String read(String resource) {
        try (InputStream in = SamplerLicenses.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IOException("Missing resource " + resource + " of " + SamplerLicenses.class.getName());
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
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

    private static final String COMMONS_MATH = """
            Apache Commons Math
            Copyright 2001-2016 The Apache Software Foundation

            This product includes software developed at
            The Apache Software Foundation (http://www.apache.org/).

            This product includes software developed for Orekit by
            CS Systèmes d'Information (http://www.c-s.fr/)
            Copyright 2010-2012 CS Systèmes d'Information""";

    private static final String COMMONS_LANG = """
            Apache Commons Lang
            Copyright 2001-2023 The Apache Software Foundation

            This product includes software developed at
            The Apache Software Foundation (https://www.apache.org/).""";

    private static final String CONTROLS_FX = """
            Copyright (c) 2013, 2022, ControlsFX
            All rights reserved.

            Some of the dialog images are from the Oxygen icon set, licensed under the Creative Commons \
            Attribution-ShareAlike 3.0 License, http://creativecommons.org/licenses/by-sa/3.0/""";

    private static final String PNGJ = """
            PNGJ : PNG image IO Java library
            Copyright 2009-2012 Hernán J. González

            This product includes software developed by:
            Hernán J. González
            (Buenos Aires, Argentina)
            hgonzalez@gmail.com
            http://hjg.com.ar/
            http://stackexchange.com/users/103559/leonbloy""";

}
