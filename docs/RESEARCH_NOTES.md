# Notas de evidencia — PumpGrid

> Apuntes de lectura de los papers de referencia (RIR/proximidad al fallo, volumen, recuperación y fatiga), guardados para que no se pierdan al compactar el contexto. Última revisión: 2026-12-19.
>
> Las notas distinguen **lo que dice el estudio** de **cómo se interpreta para PumpGrid**. No son consejo médico; las estimaciones de la app son orientativas.

## Resumen rápido: qué aporta cada paper

| Paper | Tema principal | Uso en PumpGrid |
|---|---|---|
| [Helms et al., 2016](#1-helms-et-al-2016--escala-rir-based-rpe) | Escala RPE basada en RIR | Fundamento de RIR por serie, precisión cerca del fallo, RIR objetivo por ejercicio/fase |
| [Refalo et al., 2022](#2-refalo-et-al-2022--revisión-de-alcance-proximidad-al-fallo) | Revisión de alcance sobre proximidad al fallo | Fallo no es superior para hipertrofia; más fatiga/daño/discomfort; definiciones inconsistentes |
| [Refalo et al., 2023](#3-refalo-et-al-2023--meta-análisis-proximidad-al-fallo-e-hipertrofia) | Meta-análisis de proximidad al fallo | Sin evidencia de que el fallo momentáneo sea superior; relación no lineal; VL 20–25% vs >25% sin diferencia clara |
| [Refalo et al., 2025](#4-refalo-et-al-2025--respuestas-perceptivas-fallo-vs-1-2-rir) | Respuestas perceptivas FAIL vs 1–2 RIR | FAIL produce más discomfort, más RPE de sesión y peores sensaciones; 1–2 RIR mejor adherencia percibida |
| [Schoenfeld et al., 2016/2017 (carta)](#5-schoenfeld-et-al-20162017--carta-sobre-la-relación-dosis-respuesta) | Defensa de la relación dosis-respuesta del volumen | Volumen como variable relevante; matiz: es una carta de réplica, no un ensayo clínico |
| [Schoenfeld et al., 2019](#6-schoenfeld-et-al-2019--ensayo-rct-volumen-en-hombres-entrenados) | RCT 1 vs 3 vs 5 series por ejercicio | Más volumen → más hipertrofia en algunos músculos; fuerza/endurance sin diferencia entre grupos |
| [Ferreira et al., 2017](#7-ferreira-et-al-2017--recuperación-de-pectoral-y-tríceps-tras-press-de-banca) | Recuperación de pectoral vs tríceps tras press de banca | El tríceps se recupera antes que el pectoral; apoya separar la recuperación por músculo/parte |
| [Tsartsapakis et al., 2026](#8-tsartsapakis-et-al-2026--revisión-narrativa-y-marco-de-fatiga) | Revisión narrativa 2020–2026 y marco de fatiga | Marco práctico: 12–20 series/semana, titulación, RIR 1–3, pérdida de velocidad 25–40%, ROM largo, prioridad y orden |
| [Wang et al., 2024](#9-wang-et-al-2024--fatiga-y-acoplamiento-emg-emg-en-press-de-banca) | EMG-EMG en press de banca a 60% 1RM hasta agotamiento | Fatiga progresiva de TB, AD, PM, PD, BB; acoplamiento AD-TB ↑ y BB-TB ↓ en la segunda mitad |
| [Morán-Navarro et al., 2017](#10-morán-navarro-et-al-2017--recuperación-con-fallo-vs-sin-fallo) | Tiempo de recuperación con/sin fallo | Fallo retrasa recuperación neuromuscular/metabólica vs mismo volumen sin fallo |
| [Zourdos et al., 2016](#11-zourdos-et-al-2016--escala-rpe-específica-con-rir) | Escala RPE basada en RIR | Relación inversa RIR–velocidad; precisión y experiencia; respaldo de la escala |
| [Pelland et al., 2026](#12-pelland-et-al-2026--meta-regresiones-de-volumen-y-frecuencia) | Dosis-respuesta volumen/frecuencia | Series directas/indirectas con cuantificación fraccional; rendimientos decrecientes |
| [Nolan et al., 2024](#13-nolan-et-al-2024--anticonceptivos-hormonales-e-hipertrofia-fuerza-y-potencia) | Anticonceptivos hormonales | Sin efecto significativo en hipertrofia/fuerza/potencia; evitar ajustes automáticos |
| [Grgic et al., 2017](#14-grgic-et-al-2017--descansos-cortos-vs-largos) | Descansos entre series | Posible ventaja de descansos largos en entrenados; mantener volumen |
| [Pareja-Blanco et al., 2019](#15-pareja-blanco-et-al-2019--recuperación-carga-y-pérdida-de-velocidad) | Carga y pérdida de velocidad | Mayor VL (40%) y menor carga (60%) → más fatiga y recuperación más lenta |
| [McNulty et al., 2020](#16-mcnulty-et-al-2020--fase-del-ciclo-menstrual-y-rendimiento) | Ciclo menstrual y rendimiento | Efecto trivial, algo menor en fase folicular temprana; enfoque individualizado |
| [Prevett et al., 2025](#17-prevett-et-al-2025--entrenamiento-de-fuerza-en-embarazo) | Entrenamiento de fuerza y embarazo | Beneficios maternos/neonatales; dosificación y progresión poco reportadas |
| [Andargie et al., 2025](#18-andargie-et-al-2025--ejercicio-en-embarazo-y-parto) | Ejercicio y resultados de parto | Más parto vaginal y menos cesárea; primera fase de parto más corta |
| [Elliott-Sale et al., 2020](#19-elliott-sale-et-al-2020--anticonceptivos-orales-y-rendimiento) | Anticonceptivos orales y rendimiento | Efectos triviales/inconsistentes; no justifican guía general |

---

## 1. Helms et al., 2016 — Escala RIR-based RPE

**Referencia:** Helms ER, Cronin J, Storey A, Zourdos MC. *Application of the Repetitions in Reserve-Based Rating of Perceived Exertion Scale for Resistance Training.* Strength Cond J. 2016 Aug;38(4):42–49. doi:10.1519/SSC.0000000000000218. PMID: 27531969. PMCID: PMC4961270.  
**Enlace:** https://pmc.ncbi.nlm.nih.gov/articles/PMC4961270/

### Puntos clave
- La escala RPE basada en RIR (1–10) surge porque las escalas RPE tradicionales tienen un problema: se reportan valores menores de 10 incluso al llegar al fallo voluntario. La estimación de repeticiones restantes es más exacta cuanto más cerca del fallo se está.
- Correspondencia típica: RPE 10 = 0 RIR; RPE 9 = 1 RIR; RPE 8 = 2 RIR; etc. (en la escala de Zourdos).
- La precisión depende de la experiencia: levantadores entrenados estiman mejor que novatos, y la relación inversa RIR–velocidad es más fuerte en entrenados. Los novatos deberían familiarizarse con la escala antes de usarla para prescribir intensidad.
- Ventaja práctica: permite autorregular la carga día a día, teniendo en cuenta sueño, nutrición, estrés, variabilidad biológica; no depende solo de %1RM ni de un test antiguo.
- Recomendaciones por objetivo (en el artículo):
  - **Hipertrofia:** principalmente 6–12 repeticiones con RPE 8–10 (0–2 RIR); RIR 0 (fallo) limitado a series finales y ejercicios simples/aislados; en movimientos principales (sentadilla, press banca) pueden usarse RPE 6–8 (2–4 RIR) para evitar daño/fatiga excesiva.
  - **Fuerza máxima:** intensidades 80–100% 1RM, 1–6 RM, con series de 0–3 RIR según combinación repeticiones/carga; cuidado con el fallo frecuente por fatiga/sobreentrenamiento.
  - **Resistencia muscular:** 12+ repeticiones, descansos más cortos (<2 min), RPE 9–10 (0–1 RIR).
  - **Potencia:** cargas >80% 1RM con RIR 2–3 y descansos largos; o límite de RPE 4 para potencia de baja carga.
- Los descansos largos no perjudican la hipertrofia y ayudan a mantener el volumen en series sucesivas; restringir descansos puede reducir el volumen total.
- Limitaciones reconocidas: la evidencia RIR era escasa y basada sobre todo en sentadilla con barra (y algo de press banca) en hombres jóvenes entrenados; no estaba probada en todos los ejercicios, máquinas, sexos, edades o rangos de repeticiones.

### Lectura para PumpGrid
- Apoya el uso de **RIR opcional por serie** y del **RIR objetivo por ejercicio** ya implementado.
- El motor de recuperación usa `rirFactor`: coherente con la idea de que acercarse al fallo aumenta el coste de fatiga, aunque los factores concretos de la app son heurísticos y deben seguir tratándose como estimaciones.
- La UI debería recordar que RIR es una estimación subjetiva y que conviene practicarlo; no presentarlo como una medida exacta.

---

## 2. Refalo et al., 2022 — Revisión de alcance: proximidad al fallo

**Referencia:** Refalo MC, Helms ER, Hamilton DL, Fyfe JJ. *Towards an improved understanding of proximity-to-failure in resistance training and its influence on skeletal muscle hypertrophy, neuromuscular fatigue, muscle damage, and perceived discomfort: A scoping review.* J Sports Sci. 2022 Jun;40(12):1369–1391. doi:10.1080/02640414.2022.2080165. PMID: 35658845.  
**Enlace:** https://pubmed.ncbi.nlm.nih.gov/35658845/

### Puntos clave
- Revisión de alcance PRISMA-ScR sobre tres temas: (i) fallo muscular momentáneo vs no-fallo; (ii) "set failure" (cualquier definición distinta de fallo momentáneo) vs no-fallo; (iii) distintos umbrales de pérdida de velocidad.
- No hay consenso en la literatura sobre qué es "fallo"; en los grupos "no-fallo" la proximidad real al fallo suele ser ambigua y variable entre estudios.
- Con la evidencia limitada disponible: entrenar hasta **set failure no es probablemente superior a no-fallo para hipertrofia**, pero sí puede aumentar **fatiga neuromuscular, daño muscular y discomfort percibido**, lo que puede empeorar la recuperación, el rendimiento posterior y la adherencia.
- La proximidad óptima al fallo para hipertrofia no está clara y puede estar moderada por carga, volumen, etc.

### Lectura para PumpGrid
- Justifica que el fallo no sea el valor por defecto en los planes y que RIR 1–3 sea una opción sensata.
- Justifica que la fatiga/recuperación tenga en cuenta no solo el volumen sino también lo cerca del fallo que se registra cada serie (`rirFactor`).
- Evitar mensajes del tipo "hay que llegar al fallo para crecer"; mejor "series efectivas con esfuerzo alto y controlado".

---

## 3. Refalo et al., 2023 — Meta-análisis proximidad al fallo e hipertrofia

**Referencia:** Refalo MC, Helms ER, Trexler ET, Hamilton DL, Fyfe JJ. *Influence of Resistance Training Proximity-to-Failure on Skeletal Muscle Hypertrophy: A Systematic Review with Meta-analysis.* Sports Med. 2023 Mar;53(3):649–665. doi:10.1007/s40279-022-01784-y. PMID: 36334240. PMCID: PMC9935748.  
**Enlace:** https://pmc.ncbi.nlm.nih.gov/articles/PMC9935748/

### Puntos clave
- 15 estudios con medidas de hipertrofia en adultos sanos; tres grupos de comparación (fallo momentáneo vs no-fallo; set failure vs no-fallo; umbrales de pérdida de velocidad).
- **Resultado principal:** ventaja trivial de set failure vs no-fallo en hipertrofia (ES = 0.19; IC 95% 0.00–0.37; p = 0.045), sin moderación por volume load (p = 0.884) ni carga relativa (p = 0.525).
- Subanálisis: **sin ventaja** de fallo momentáneo vs no-fallo (ES = 0.12; IC −0.13–0.37; p = 0.343); **sin diferencia** entre umbrales de velocidad high (>25%) vs moderate (20–25%) (ES = 0.08; IC −0.16–0.32; p = 0.529).
- No se encontró ventaja general del fallo momentáneo; los umbrales más altos de pérdida de velocidad (teóricamente más cerca del fallo) no siempre producen más hipertrofia → relación potencialmente **no lineal**.
- En cargas bajas (≤50% 1RM) el ES a favor de set failure fue algo mayor (ES = 0.28) que con cargas altas (>50% 1RM; ES = 0.15), lo que sugiere que con cargas ligeras haría falta acercarse más al fallo para reclutar fibras.
- Aplicación práctica del propio artículo: alcanzar una proximidad razonable al fallo junto con un volumen adecuado (~12–20 series/semana por músculo en promedio) parece clave, más que el fallo momentáneo en sí. El fallo podría reservarse según seguridad/fatiga: ejercicios simples (monoarticulares, máquinas, menor demanda cardiovascular), última serie, bajo volumen/frecuencia, entrenados, cargas bajas.
- Limitaciones: pocos estudios, power limitado; la asunción r = 0.75 para correlaciones pre-post es sensible (con r < 0.73 la significación cambiaba); pocos estudios en entrenados (2 de 9 en themes A/B); gran heterogeneidad de definiciones de fallo.

### Lectura para PumpGrid
- Refuerza que no se debe tratar el fallo como obligatorio y que la dosis de esfuerzo debe equilibrarse con volumen y recuperación.
- Posible mejora futura: que el motor de fatiga/recuperación o las sugerencias de RIR distingan algo más entre **cargas altas vs bajas** o entre **bajo volumen** y ejercicios **aislados vs compuestos**.
- No usar el resultado trivial (ES 0.19) como justificación para empujar a fallo por defecto; la conclusión práctica es que no hace falta.

---

## 4. Refalo et al., 2025 — Respuestas perceptivas: fallo vs 1–2 RIR

**Referencia:** Refalo MC, Helms ER, Hamilton DL, Fyfe JJ. *The Effect of Proximity-To-Failure on Perceptual Responses to Resistance Training.* Eur J Sport Sci. 2025 Mar;25(3):e12266. doi:10.1002/ejsc.12266. PMID: 39960821. PMCID: PMC11832030.  
**Enlace:** https://pmc.ncbi.nlm.nih.gov/articles/PMC11832030/ (Wiley: https://doi.org/10.1002/ejsc.12266)

### Puntos clave
- Ensayo de 8 semanas, 2 sesiones/semana, en adultos entrenados (12 hombres, 6 mujeres; ~7.6 años de experiencia). Una pierna entrenaba al fallo momentáneo (FAIL) y la otra con 2 RIR en prensa de pierna y 1 RIR en extensión de pierna (RIR), con volumen igualado/similar.
- Medidas en semanas 1, 4 y 8: discomfort percibido por serie (RPD), RPE de sesión (escala CR-10) y sensaciones generales (Feeling Scale, FS).
- **Resultados promedio:**
  - RPD: FAIL 5.1 vs RIR 4.1 (diferencia ~0.9 puntos; pd = 100%).
  - RPE de sesión: FAIL 5.4 vs RIR 4.3 (diferencia ~1.1; pd = 100%).
  - FS: RIR más positivo (+1.2) vs FAIL (+0.3 aproximadamente; pd = 100%).
- Aunque las diferencias medias son "ligeras", en la semana 8 fueron algo mayores (RPD 1.2; RPE 1.3; FS 1.5), sobre todo porque FAIL no mejoró con el tiempo e incluso empeoró en sensaciones.
- La precisión del RIR fue buena en promedio (<1 repetición de error respecto a los objetivos 1–2 RIR).
- Adherencia alta (97.5% de sesiones). Ocho participantes tuvieron molestias musculoesqueléticas leves (FAIL = 5, RIR = 3).
- Recomendación de los autores: valorar RPD, RPE de sesión y FS para ajustar proximidad al fallo, adherencia y posibles deloads; quienes sientan mucho malestar con el fallo pueden hacer la mayoría del volumen con 1–2 RIR, con adaptaciones similares según su ensayo principal previo.
- Limitaciones: muestra pequeña, solo 2 ejercicios de miembro inferior, 3 puntos temporales, no se comparó por sexo, resultados ordinales tratados como continuos, y el FS/volumen pudo verse influido por factores externos.

### Lectura para PumpGrid
- Apoya el uso de **RIR 1–3** como opción por defecto y de registrar RIR por serie.
- Como PumpGrid no tiene un cuestionario de FS/RPD por ahora, los check-ins de recuperación y el registro de RIR son el sustituto práctico más cercano; no sería descabellado añadir en el futuro un registro opcional de esfuerzo percibido o sensaciones si se quiere.
- El mensaje de UI "dejar 1–3 repeticiones en reserva" está alineado con la evidencia; no hace falta empujar al fallo para que un plan sea "válido".

---

## 5. Schoenfeld et al., 2016/2017 — Carta sobre la relación dosis-respuesta

**Referencia:** Schoenfeld BJ, Ogborn D, Krieger JW. *The dose–response relationship between resistance training volume and muscle hypertrophy: are there really still any doubts?* J Sports Sci. 2017 Oct;35(20):1985–1987 (online 2016). doi:10.1080/02640414.2016.1243800. PMID: 27805470.  
**Enlace:** https://doi.org/10.1080/02640414.2016.1243800  
**Contexto:** es una **carta de réplica** a Arruda et al. (*Reliability of meta-analyses to evaluate resistance training programmes*, J Sports Sci. 2016;35(20):1982–1984, doi:10.1080/02640414.2016.1243799), que criticaba el meta-análisis de Schoenfeld, Ogborn y Krieger (*Dose-response relationship between weekly resistance training volume and increases in muscle mass*, J Sports Sci. 2017;35(11):1073–1082, doi:10.1080/02640414.2016.1210197).

### Puntos clave de la carta
- Defiende que su meta-análisis es válido porque aisló estudios donde solo se manipulaba el número de series; 13 de 15 estudios favorecían protocolos de mayor volumen (solo 1 favorecía menor).
- Sostiene que el modelo multinivel usado es conservador y adecuado para heterogeneidad, y que se incluyeron covariables como sexo, duración y zona corporal; niega que haya evidencia de que el fallo momentáneo fuera imprescindible para los resultados.
- Presenta datos mecanicistas (mayor respuesta de síntesis proteica con más volumen) como apoyo.
- Concluye que hay evidencia de relación dosis-respuesta y afirma que se necesita un **mínimo de 10+ series por músculo por semana** para maximizar la hipertrofia, señalando que falta determinar el límite superior.
- También aclara que su tabla 1 debía decir "series semanales por grupo muscular", no por ejercicio, e indica que los ejercicios multiarticulares se contabilizaron para los músculos implicados (p. ej., brazos en presses/remos).

### Matiz importante (crítica de Arruda et al.)
- Arruda et al. cuestionaban la fiabilidad de los meta-análisis por heterogeneidad metodológica, variables de entrenamiento no controladas, distintos niveles de esfuerzo/fallo, diferentes niveles de entrenamiento y el uso de medidas indirectas; Schoenfeld et al. responden punto por punto.
- No es un estudio experimental nuevo ni una revisión sistemática; es una discusión metodológica. Conviene citarla como parte del debate histórico, no como prueba única.

### Lectura para PumpGrid
- Refuerza que el **volumen semanal por músculo** es una variable importante a mostrar/registrar.
- En la app conviene contar el volumen por **parte muscular ponderada** (como ya hace `MuscleActivationEngine`), no solo por ejercicio, para no ignorar el trabajo indirecto de multiarticulares.
- El "10+ series" de esta carta es un umbral mínimo defendido en 2016; la evidencia posterior (Schoenfeld 2019 y la revisión de 2026) afina hacia un rango de **12–20 series/semana** como punto de partida, con rendimientos decrecientes y diferencias entre músculos.

---

## 6. Schoenfeld et al., 2019 — Ensayo RCT: volumen en hombres entrenados

**Referencia:** Schoenfeld BJ, Contreras B, Krieger J, Grgic J, Delcastillo K, Belliard R, Alto A. *Resistance Training Volume Enhances Muscle Hypertrophy but Not Strength in Trained Men.* Med Sci Sports Exerc. 2019 Jan;51(1):94–103. doi:10.1249/MSS.0000000000001764. PMID: 30153194. PMCID: PMC6303131.  
**Enlace:** https://pmc.ncbi.nlm.nih.gov/articles/PMC6303131/

### Puntos clave
- Ensayo aleatorizado en 34 hombres entrenados en resistencia (de 45 reclutados; 11 abandonos), 8 semanas, 3 sesiones/semana no consecutivas.
- Grupos: **1 serie** por ejercicio/sesión (bajo volumen), **3 series** (moderado) y **5 series** (alto), con 7 ejercicios por sesión (press banca, press militar, jalón, remo, sentadilla, prensa, extensión). En la práctica, el volumen semanal por grupo muscular fue muy diferente entre grupos (p. ej., ~6–9 vs 18–27 vs 30–45 series semanales según tren superior/inferior; el texto describe 6 y 9 para 1SET, 18 y 27 para 3SET, 30 y 45 para 5SET).
- **Fuerza y resistencia:** todos los grupos mejoraron 1RM de sentadilla y press banca y resistencia (50% 1RM press banca hasta fallo), pero **sin diferencias significativas entre grupos**.
- **Hipertrofia (ecografía):** todos mejoraron en la mayoría de sitios, pero los grupos de mayor volumen lograron más crecimiento en **flexores del codo, muslo medio y muslo lateral**. Los extensores del codo mostraron una tendencia gradual (solo 5SET tuvo aumento significativo respecto a baseline; ES 0.12 / 0.30 / 0.55 para 1/3/5 series), sin diferencia significativa global entre condiciones.
- Magnitudes del artículo: muslo medio +3.4% (1SET) vs +12.5% (5SET); muslo lateral +5.0% vs +13.7%; extensores del codo +1.1% vs +5.5%.
- Tiempo por sesión: ~13 min (1SET), ~40 min (3SET), ~68 min (5SET).
- Conclusión: el volumen sigue una **relación dosis-respuesta** para hipertrofia en entrenados, mientras que fuerza/endurance pueden mantenerse con volúmenes bajos/moderados si la intensidad/efort es adecuada.
- Limitaciones: muestra pequeña, solo hombres jóvenes entrenados, duración 8 semanas, medidas de engrosamiento solo en el vientre muscular (puede perder hipertrofia regional), ejercicios de tren superior solo multiarticulares, posibles diferencias por novedad del entrenamiento.

### Lectura para PumpGrid
- Justifica mostrar **volumen acumulado por músculo/parte** y que el motor de progreso/volumen no lo trate como lineal infinito.
- El detalle de que **el tríceps (extensores del codo) respondió menos al volumen extra** encaja con la idea de que no todos los músculos necesitan el mismo volumen y con que el tríceps recibe estímulo indirecto en presses.
- La hipertrofia regional refuerza la utilidad de distinguir partes (p. ej., pecho superior/inferior, cuádriceps/partes) y no solo el músculo padre.
- No asumir que más volumen siempre = más fuerza; el mensaje de la app debe separar hipertrofia/volumen de fuerza/rendimiento.

---

## 7. Ferreira et al., 2017 — Recuperación de pectoral y tríceps tras press de banca

**Referencia:** Ferreira DV, Gentil P, Soares SRS, Bottaro M. *Recovery of pectoralis major and triceps brachii after bench press exercise.* Muscle Nerve. 2017 Nov;56(5):963–967. doi:10.1002/mus.25541. PMID: 28029681.  
**Enlace:** https://pubmed.ncbi.nlm.nih.gov/28029681/

### Puntos clave
- 18 voluntarios entrenados; realizaron **8 series de press de banca al fallo momentáneo** y se evaluó el **pico de torque y trabajo total** de pectoral mayor (PM) y tríceps braquial (TB) en dinámetro isocinético a lo largo del tiempo.
- **Pectoral mayor:** el pico de torque y el trabajo total siguieron por debajo del baseline hasta **72 h y 96 h**, respectivamente.
- **Tríceps braquial:** el pico de torque solo fue diferente inmediatamente después del entrenamiento; el trabajo total fue menor inmediatamente y a las **48 h**.
- Los valores normalizados de pico de torque solo difirieron entre TB y PM a las 48 h.
- Conclusión de los autores: aunque las diferencias entre músculos fueron pequeñas y no siempre significativas, el press de banca al fallo parece generar un estrés similar en ambos; el pectoral mostró una recuperación algo más prolongada en varias medidas.
- Limitaciones: muestra pequeña (n=18), solo hombres entrenados, un ejercicio, 8 series al fallo (protocolo muy fatigante), medidas isocinéticas; el trabajo total y el pico de torque no son lo mismo y la significación estadística varió entre medidas.

### Lectura para PumpGrid
- Apoya que la recuperación se modele **por músculo** (y por tanto por parte) y no como un único estado global de "sesión".
- El press de banca produce fatiga tanto en pectoral como en tríceps, pero el **tríceps se recupera antes** que el pectoral en este protocolo; encaja con dar al tríceps un estímulo menor cuando actúa como secundario en un press frente a un ejercicio directo de tríceps.
- No usar los tiempos exactos (72–96 h) como constantes universales: la app ya usa vidas medias configurables/calibrables por check-in; este paper es una referencia cualitativa de que las diferencias existen.
- Nota: el protocolo fue al fallo con 8 series; PumpGrid trabaja con estimaciones basadas en RIR y series, no con cinética isocinética. Tratar como orientación, no como fórmula exacta.

---

## 8. Tsartsapakis et al., 2026 — Revisión narrativa y marco de fatiga

**Referencia:** Tsartsapakis I, Trigonis I, Lyrtzis C, Zaras N, Gerou M, Lola A. *Resistance Training for Hypertrophy in Trained Populations: A Narrative Review and Fatigue-Management Framework (2020–2026).* J Funct Morphol Kinesiol. 2026;11(4):454. doi:10.3390/jfmk11040454.  
**Enlace:** https://www.mdpi.com/2411-5142/11/4/454

### Puntos clave
- Revisión narrativa (no sistemática) de la evidencia 2020–2026 en adultos entrenados; 32 estudios como base principal. Propone el **Stimulus-to-Fatigue Ratio (SFR)** como heurística: tensión mecánica frente a fatiga generada.
- **Volumen semanal:**
  - Relación **no lineal** con la hipertrofia; rendimientos decrecientes.
  - Rango práctico inicial defendible: **12–20 series por grupo muscular por semana**, pero no es una regla fija: debe titularse según tolerancia y recuperación.
  - Heterogeneidad entre músculos: cuádriceps y flexores del codo responden bien al extremo alto; tríceps y cadena posterior muestran efectos menos consistentes/saturación más temprana (hamstrings con datos escasos).
  - Contar también el **volumen indirecto** de multiarticulares (p. ej., remo con barra cuenta ~0.5–1 serie indirecta para bíceps); si no se contabiliza, se puede exceder la capacidad de recuperación de músculos pequeños.
  - Hipertrofia **regional**: distintas cabezas/porciones del mismo músculo pueden responder de forma diferente según ejercicio y biomecánica.
- **Proximidad al fallo / RIR:**
  - El fallo no es obligatorio cuando el volumen es adecuado; con volumen equiparado, adaptaciones de hipertrofia/fuerza similares entre fallo y no-fallo.
  - El fallo impone mayor fatiga neuromuscular aguda, RPE más alto y recuperación más prolongada.
  - Objetivo práctico para la mayoría de series: **1–3 RIR**; en aislamiento con poca fatiga sistémica se puede apretar a **0–1 RIR**. Fallo reservado para contextos concretos (p. ej., cargas bajas o calibración), no como estrategia por defecto.
  - Precisión del RIR: buena cerca del fallo (0–2 RIR) y con cargas moderadas-altas (≥75% 1RM); se deteriora con ≥4 RIR y cargas ligeras; es entrenable.
  - **VBT:** para hipertrofia, umbral de **pérdida de velocidad ~25–40%** (con matices; no extrapolar beneficios de rendimiento a hipertrofia).
- **Selección y orden de ejercicios:**
  - Multiarticulares/axiales (sentadilla, peso muerto, remos) generan más fatiga sistémica; aislados concentran fatiga local. Con volumen igualado, multiarticulares no son automáticamente superiores para hipertrofia.
  - Priorizar primero el músculo/patrón que más tensión mecánica necesite ("priority principle").
  - La **activación aguda por EMG no debe interpretarse automáticamente como más tensión mecánica ni como predictor de hipertrofia** a largo plazo.
- **Rango de movimiento / longitud muscular:**
  - La tensión a **longitudes musculares largas** es un driver clave; el ROM completo sigue siendo el default razonable.
  - **Fraciones alargadas (lengthened partials)** pueden ser útiles de forma dirigida, sobre todo en **gastrocnemio y cuádriceps** (y en isometrías largas); la evidencia en tren superior (flexores del codo, tríceps, pectoral) es mixta y no justifica usarlas como regla universal. Fracciones acortadas no se recomiendan como driver principal.
- **Algoritmo práctico (4 pasos):**
  1. **Volumen:** iniciar en 12–20 series/semana por grupo; si hay marcadores de recuperación alterados (RPE de sesión elevado, dolor prolongado, sueño perturbado, motivación baja), reducir ~20%; si la recuperación está bien pero el progreso se estanca, subir 1–2 series/semana por grupo y reevaluar a las 2–4 semanas.
  2. **Selección/orden:** si la recuperación está comprometida, sustituir compuestos muy taxantes por aislados más específicos; poner primero el grupo prioritario.
  3. **Esfuerzo:** VBT si hay tecnología (VL 25–40%) o RIR 1–3 (0–1 en aislados).
  4. **Biomecánica:** ROM completo por defecto; usar lengthened partials de forma selectiva (gemelo/cuádriceps) para estancamientos o crecimiento regional.
- Limitaciones declaradas por los autores: revisión narrativa con posible sesgo de selección; heterogeneidad de estudios y de definición de "entrenado"; muchos estudios usan ecografía de espesor muscular; datos a largo plazo escasos; el algoritmo y las magnitudes de titulación (~20%, +1–2 series, reevaluar 2–4 semanas) son **reglas prácticas derivadas de expertos, no umbrales validados**; el SFR es una heurística cualitativa, no una métrica fisiológica medible.

### Lectura para PumpGrid
- Es el paper más directamente alineado con el diseño de producto: volumen por músculo/parte, recuperación por fatiga, RIR, prioridad y progresión.
- Refuerza:
  - Mostrar volumen semanal por músculo/parte y avisar de rendimientos decrecientes, no como barrera médica.
  - Tratar el fallo como opcional y no como requisito.
  - Sugerir RIR 1–3 por defecto (0–1 en aislados de baja fatiga) y no programar fallo constante.
  - Distinguir músculos con más/menos respuesta al volumen (cuádriceps/bíceps vs tríceps/isquios) sin convertirlo en reglas rígidas.
  - Posible evolución futura: contar volumen indirecto de multiarticulares (ya se aproxima con la ponderación por dominancia), avisos de titulación, y soporte para RIR/VL o notas de esfuerzo percibido.
- Ojo: no presentar "12–20 series" como verdad absoluta; la propia revisión lo describe como rango inicial y las reglas de ajuste como heurísticas.

---

## 9. Wang et al., 2024 — Fatiga y acoplamiento EMG-EMG en press de banca

**Referencia:** Wang L, Tao H, Chen Q, Qiao M, Song X, Niu W. *Effect of fatigue on intermuscular EMG-EMG coupling during bench press exercise at 60% 1RM workload in males.* Front Hum Neurosci. 2024 Oct 22;18:1472075. doi:10.3389/fnhum.2024.1472075. PMID: 39502787. PMCID: PMC11534801.  
**Enlace:** https://pmc.ncbi.nlm.nih.gov/articles/PMC11534801/

### Puntos clave
- 31 hombres jóvenes sanos; press de banca en máquina Smith al **60% 1RM hasta el agotamiento** (media ≈15.35 repeticiones). EMG de superficie en tríceps braquial (TB, cabeza larga), bíceps braquial (BB), deltoides anterior (AD), deltoides posterior (PD) y pectoral mayor (PM, porción superior). Se comparó la primera mitad vs la segunda mitad de la serie (más fatiga).
- **EMG:** en la segunda mitad aumentaron RMS de todos los músculos (TB, AD, PD, PM, BB) y disminuyó la frecuencia mediana (MF), patrón clásico de fatiga muscular progresiva. El aumento de RMS fue significativo con el tiempo excepto en BB.
- **Acoplamiento EMG-EMG (PSI) en banda gamma:**
  - Disminuyó significativamente en el par antagonista **BB–TB** (p = 0.006).
  - Aumentó significativamente en el par sinergista **AD–TB** (p = 0.013).
  - No hubo cambios significativos en otras bandas ni en los otros pares (AD–PM, AD–PD) en alfa/beta/gamma.
- Interpretación de los autores: en fatiga, aumenta la sincronización neural entre deltoides anterior y tríceps (mecanismos supraespinales para compensar la caída de fuerza) y cambia el acoplamiento con el bíceps antagonista; el BB se comporta como estabilizador/antagonista y no mostró fatiga significativa en amplitud.
- Relevancia para el press de banca: confirma que AD, TB y PM están activos y se fatigan progresivamente en una serie de press de banca; el patrón de coordinación cambia al fatigarse.
- Limitaciones: solo hombres jóvenes, un ejercicio (Smith), 60% 1RM hasta agotamiento, EMG solo lado derecho, solo 5 músculos (faltan deltoides medio, trapecio, dorsal), posible crosstalk, y **la EMG mide activación eléctrica, no hipertrofia**; ritmo autoseleccionado y velocidad variable entre sujetos.

### Lectura para PumpGrid
- Apoya cualitativamente la asignación de dominancia del press de banca: **pectoral + deltoides anterior + tríceps** son protagonistas; no es solo "pecho".
- Apoya que la fatiga cambia la coordinación y que series cerca del agotamiento acumulan fatiga en varios músculos a la vez (coherente con que el motor reparta estímulo al pectoral, deltoides y tríceps).
- **Cautela:** no usar los datos EMG para derivar porcentajes exactos de contribución al volumen o a la hipertrofia; el propio paper de revisión 2026 advierte que EMG agudo ≠ tensión mecánica ni predictor de hipertrofia. Nuestros porcentajes (p. ej., pecho superior 0.32, deltoides ×1.2 en inclinado, etc.) son heurísticos y deben etiquetarse como estimaciones de dominancia, no como verdad fisiológica medida.
- El estudio es de fatiga dentro de una serie al fallo y no cuantifica recuperación entre sesiones; para recuperación usar sobre todo el paper de Ferreira 2017 y los modelos de fatiga.

---

## 10. Morán-Navarro et al., 2017 — Recuperación con fallo vs sin fallo

**Referencia:** Morán-Navarro R, Pérez CE, Mora-Rodríguez R, de la Cruz-Sánchez E, González-Badillo JJ, Sánchez-Medina L, Pallarés JG. *Time course of recovery following resistance training leading or not to failure.* Eur J Appl Physiol. 2017 Dec;117(12):2387–2399. doi:10.1007/s00421-017-3725-7. PMID: 28965198.  
**Enlace:** https://pubmed.ncbi.nlm.nih.gov/28965198/

### Puntos clave
- 10 hombres entrenados completaron tres protocolos en press banca y sentadilla: `3×5(10)`, `6×5(10)` y `3×10(10)` (series × repeticiones con el máximo posible entre paréntesis). Se midieron rendimiento neuromuscular (CMJ, velocidad contra V1 y 75% 1RM), amonio, GH y CK desde −12 h hasta +72 h.
- Entrenar al fallo en cada serie (`3×10(10)`) produjo una caída aguda mayor de CMJ y velocidad que completar el **mismo volumen total** sin fallo (`6×5(10)`).
- La recuperación de `3×5(10)` y `6×5(10)` fue significativamente más rápida entre 24 y 48 h; el fallo retrasó la recuperación neuromuscular y de marcadores metabólicos/hormonales.
- Conclusión: evitar el fallo permite llegar antes a la siguiente sesión en mejores condiciones.

### Lectura para PumpGrid
- Respalda el castigo de fatiga por acercarse al fallo (`rirFactor`) y que el fallo no sea el valor por defecto.
- Refuerza que **el volumen no es lo único**: el mismo volumen al fallo cuesta más recuperación.
- Posible mejora futura: si el usuario registra RIR 0 de forma repetida, mostrar aviso de fatiga/recuperación más conservador; los factores actuales son heurísticos.

### Limitaciones
- Muestra pequeña (n = 10), solo hombres entrenados, dos ejercicios y seguimiento de 72 h; los tiempos exactos no son extrapolables a todos los ejercicios o poblaciones.

---

## 11. Zourdos et al., 2016 — Escala RPE específica con RIR

**Referencia:** Zourdos MC, Klemp A, Dolan C, Quiles JM, Schau KA, Jo E, Helms E, Esgro B, Duncan S, Garcia Merino S, Blanco R. *Novel Resistance Training-Specific Rating of Perceived Exertion Scale Measuring Repetitions in Reserve.* J Strength Cond Res. 2016 Jan;30(1):267–275. doi:10.1519/JSC.0000000000001049. PMID: 26049792.  
**Enlace:** https://pubmed.ncbi.nlm.nih.gov/26049792/

### Puntos clave
- 29 personas (15 con experiencia y 14 novatas) hicieron 1RM en sentadilla, repeticiones únicas al 60, 75, 90 y 100% 1RM y una serie de 8 repeticiones al 70% 1RM. Reportaron RPE asociado a RIR (RPE 10 = 0 RIR, 9 = 1 RIR, etc.) y se registró velocidad.
- Los entrenados mostraron velocidades medias más lentas al 100% y 90% 1RM y RPE más alto en 1RM (9,80 ± 0,18 vs 8,96 ± 0,43; p = 0,023).
- Relación inversa fuerte entre velocidad media y RPE/RIR: r = −0,88 en entrenados y r = −0,77 en novatos. No hubo diferencias significativas entre grupos al 60/75% ni en la serie de 8 reps al 70%.
- La escala RIR es una herramienta práctica para ajustar carga diaria y obtener feedback, pero la precisión es menor en novatos y lejos del fallo.

### Lectura para PumpGrid
- Respalda la escala RIR usada en la app y la precarga/sugerencia de RIR objetivo.
- La precisión depende de experiencia y proximidad al fallo: la UI no debe presentar el RIR como una medición exacta, sino como estimación editable.
- Futuro: mostrar recordatorio/ayuda de calibración de RIR para usuarios novatos.

### Limitaciones
- Solo sentadilla, muestra pequeña y diseño transversal; no cuantifica velocidad en la app; la escala no está validada en todos los ejercicios o máquinas.

---

## 12. Pelland et al., 2026 — Meta-regresiones de volumen y frecuencia

**Referencia:** Pelland JC, Remmert JF, Robinson ZP, Hinson SR, Zourdos MC. *The Resistance Training Dose Response: Meta-Regressions Exploring the Effects of Weekly Volume and Frequency on Muscle Hypertrophy and Strength Gains.* Sports Med. 2026 Feb;56(2):481–505. doi:10.1007/s40279-025-02344-w. PMID: 41343037.  
**Enlace:** https://pubmed.ncbi.nlm.nih.gov/41343037/

### Puntos clave
- Meta-regresiones de 67 estudios y 2058 participantes (79,1% hombres, 20,9% mujeres; edad media 25,16 ± 5,22 años), ajustadas por duración y nivel de entrenamiento.
- Las series se clasificaron como directas o indirectas; la cuantificación **fraccional** (series indirectas = 0,5; "total" = 1; "direct" = 0) fue el método con evidencia relativamente más fuerte y se usó en los modelos principales.
- **Volumen:** probabilidad posterior del 100% de que la pendiente marginal sea > 0 para hipertrofia y fuerza, pero ambos modelos muestran **rendimientos decrecientes** (mucho más marcados en fuerza).
- **Frecuencia:** para hipertrofia la probabilidad de efecto fue < 100% (compatible con efecto negligible); para fuerza fue del 100% con rendimientos decrecientes.
- Conclusión: distinguir series directas e indirectas es esencial; volumen y frecuencia tienen curvas dosis-respuesta distintas para hipertrofia y fuerza.

### Lectura para PumpGrid
- Respalda directamente nuestro **volumen ponderado por parte muscular** en lugar de contar solo series directas: los sinergistas reciben una fracción del volumen efectivo.
- Refuerza mostrar series efectivas/volumen indirecto y no solo kg totales; futura mejora: añadir una tarjeta de **series efectivas semanales por músculo/parte** con ponderación fraccional parecida a la del motor de dominancia.
- La frecuencia no parece determinante para hipertrofia (sí para fuerza): no forzar más frecuencia como "más volumen" automáticamente.

### Limitaciones
- Es un metaanálisis de regresión con datos agregados y heterogéneos; la clasificación directa/indirecta tiene decisiones metodológicas; la mayoría de protocolos no son de élite.

---

## 13. Nolan et al., 2024 — Anticonceptivos hormonales e hipertrofia, fuerza y potencia

**Referencia:** Nolan D, McNulty KL, Manninen M, Egan B. *The Effect of Hormonal Contraceptive Use on Skeletal Muscle Hypertrophy, Power and Strength Adaptations to Resistance Exercise Training: A Systematic Review and Multilevel Meta-analysis.* Sports Med. 2024 Jan;54(1):105–125. doi:10.1007/s40279-023-01911-3. PMID: 37755666. PMCID: PMC10798924.  
**Enlace:** https://pubmed.ncbi.nlm.nih.gov/37755666/

### Puntos clave
- Revisión sistemática y metaanálisis multinivel de 8 estudios (54 efectos, 325 participantes); todos investigaban anticonceptivos orales (OCP), ninguno otros métodos hormonales.
- Sin efecto significativo del uso de OCP sobre hipertrofia (0,01; IC 95% −0,11 a 0,13; p = 0,90), potencia (−0,04; IC −0,93 a 0,84; p = 0,80) ni fuerza (0,10; IC −0,08 a 0,28; p = 0,20).
- Conclusión: no hay base para aconsejar a favor o en contra de OCP para adaptaciones al entrenamiento; mejor enfoque individualizado.

### Lectura para PumpGrid
- No introducir ajustes automáticos de volumen/recuperación por uso de anticonceptivos hormonales; la evidencia no los respalda.
- Si en el futuro se añade seguimiento de ciclo/anticonceptivos, tratarlo como contexto opcional y personal, sin promesas de rendimiento.

### Limitaciones
- Solo 8 estudios, todos con anticonceptivos orales; muestras pequeñas; no cubre implantes, DIU hormonal ni otras formas.

---

## 14. Grgic et al., 2017 — Descansos cortos vs largos

**Referencia:** Grgic J, Lazinica B, Mikulic P, Krieger JW, Schoenfeld BJ. *The effects of short versus long inter-set rest intervals in resistance training on measures of muscle hypertrophy: A systematic review.* Eur J Sport Sci. 2017 Sep;17(8):983–993. doi:10.1080/17461391.2017.1340524. PMID: 28641044.  
**Enlace:** https://pubmed.ncbi.nlm.nih.gov/28641044/

### Puntos clave
- Revisión sistemática de 6 estudios que comparaban descansos cortos (≤60 s) vs largos (>60 s) en entrenamiento de fuerza dinámico, con la misma intervención salvo el descanso.
- La evidencia actual indica que **tanto cortos como largos pueden ser útiles** para hipertrofia; los hallazgos más recientes en entrenados sugieren una posible ventaja de descansos largos.
- Pocos estudios con diseños similares; se necesita más investigación para diferenciar claramente ambas estrategias.

### Lectura para PumpGrid
- El descanso por defecto de 120 s y la personalización por ejercicio/plan están alineados con la evidencia práctica.
- No penalizar descansos largos en la app ni sugerir descansos cortos como obligatorios para hipertrofia; permitir ajustar `restSec` ampliamente.

### Limitaciones
- Solo 6 estudios, heterogéneos, con distintas medidas de hipertrofia y poblaciones.

---

## 15. Pareja-Blanco et al., 2019 — Recuperación, carga y pérdida de velocidad

**Referencia:** Pareja-Blanco F, Villalba-Fernández A, Cornejo-Daza PJ, Sánchez-Valdepeñas J, González-Badillo JJ. *Time Course of Recovery Following Resistance Exercise with Different Loading Magnitudes and Velocity Loss in the Set.* Sports (Basel). 2019 Mar 4;7(3):59. doi:10.3390/sports7030059. PMID: 30836680. PMCID: PMC6473797.  
**Enlace:** https://pubmed.ncbi.nlm.nih.gov/30836680/

### Puntos clave
- 17 hombres realizaron cuatro protocolos de sentadilla completa: 60% 1RM con pérdida de velocidad del 20% (60-20) o 40% (60-40), y 80% 1RM con 20% (80-20) o 40% (80-40).
- Se evaluó velocidad contra V1-load, CMJ y sprint de 20 m antes, después y a 6, 24 y 48 h.
- **40% de pérdida de velocidad y 60% de carga** produjeron mayor fatiga y recuperación más lenta que 20% de pérdida y 80% de carga.
- 60-40 mostró mayores deterioros post; 60-20 y 80-40 seguían con deterioro a 6 y 24 h respectivamente; CMJ disminuido hasta 24 h en 60-20/60-40.

### Lectura para PumpGrid
- Respalda que la fatiga no solo depende de reps/series: acercarse al fallo (mayor pérdida de velocidad o menor RIR) y usar cargas bajas con muchas reps puede retrasar la recuperación.
- Nuestro `rirFactor` y `repFactor` capturan parte de esto de forma simplificada; posible mejora futura: aumentar el peso de la carga relativa/repeticiones en el estímulo cuando el RIR es bajo o las reps son altas.
- Si en el futuro se importan datos de velocidad (VBT), se podría usar VL 25–40% como referencia de proximidad al fallo.

### Limitaciones
- n = 17, solo hombres, solo sentadilla, protocolos específicos y seguimiento máximo de 48 h.

---

## 16. McNulty et al., 2020 — Fase del ciclo menstrual y rendimiento

**Referencia:** McNulty KL, Elliott-Sale KJ, Dolan E, Swinton PA, Ansdell P, Goodall S, Thomas K, Hicks KM. *The Effects of Menstrual Cycle Phase on Exercise Performance in Eumenorrheic Women: A Systematic Review and Meta-Analysis.* Sports Med. 2020 Oct;50(10):1813–1827. doi:10.1007/s40279-020-01319-3. PMID: 32661839. PMCID: PMC7497427.  
**Enlace:** https://pubmed.ncbi.nlm.nih.gov/32661839/

### Puntos clave
- Revisión sistemática/metaanálisis de 78 estudios; 51 en el análisis inicial por pares y 73 en red.
- Para rendimiento de resistencia y fuerza el efecto global fue **trivial**; se observó una reducción pequeña en la fase folicular temprana respecto a fase folicular tardía (ES0,5 = −0,14; CrI 95% −0,26 a −0,03), con la fase folicular temprana con menor SUCRA (30%) y el resto 53–55%.
- Calidad de evidencia baja, gran variación entre estudios y entre personas.
- Conclusión: no se pueden formar guías generales de rendimiento por fase; se recomienda enfoque individualizado según respuesta personal.

### Lectura para PumpGrid
- No ajustar automáticamente cargas/volumen por fase del ciclo con base en efectos poblacionales triviales; el seguimiento de ciclo (si existe) debe ser informativo/opcional.
- Futuro: registrar cómo se siente la usuaria en cada fase y usar sus datos/check-ins, no una regla fija del calendario.

### Limitaciones
- Evidencia de baja calidad, métodos heterogéneos de determinación de fase y pocos estudios de alta calidad.

---

## 17. Prevett et al., 2025 — Entrenamiento de fuerza en embarazo

**Referencia:** Prevett C, Gingerich J, Sivak A, Davenport MH. *Resistance training in pregnancy: systematic review and meta-analysis of pregnancy, delivery, fetal and pelvic floor outcomes and call to action.* Br J Sports Med. 2025 Jul 31;59(16):1173–1182. doi:10.1136/bjsports-2024-109123. PMID: 40610191.  
**Enlace:** https://pubmed.ncbi.nlm.nih.gov/40610191/

### Puntos clave
- 50 estudios (47 619 participantes, 14 países): 45 ECA, 3 no aleatorizados y 2 observacionales; riesgo de sesgo bajo en 16, moderado en 27 y alto en 7.
- El 90% fueron programas multicomponente con dosis de entrenamiento de fuerza generalmente baja-moderada; el reporte de prescripción, progresión y carga fue pobre.
- El entrenamiento de fuerza se asoció con menor odds de hipertensión gestacional (OR 0,42; IC 95% 0,27–0,66; I² = 0%), diabetes gestacional (OR 0,62; 0,48–0,79; I² = 0%), trastornos del estado de ánimo perinatales (OR 0,48; 0,32–0,73; I² = 0%) y macrosomía (OR 0,67; 0,50–0,88; I² = 23%).
- Conclusión: beneficios significativos para la salud durante el embarazo; faltan estudios con prescripción y progresión de fuerza bien definidas.

### Lectura para PumpGrid
- Apoya mensajes generales de que el entrenamiento de fuerza es beneficioso durante el embarazo, sin prometer reducir riesgos concretos ni sustituir consejo médico.
- Si la app tiene modo embarazo/contexto de ciclo, no debe inventar dosis o progresiones específicas con base en esta evidencia; mantener aviso de consultar con profesional y permitir ajustes individuales.
- No cambiar el motor de recuperación por embarazo sin evidencia específica de dosificación.

### Limitaciones
- Predominio de intervenciones multicomponente, dosis bajas-moderadas y reporte deficiente de la prescripción de fuerza; heterogeneidad de poblaciones y programas.

---

## 18. Andargie et al., 2025 — Ejercicio en embarazo y parto

**Referencia:** Andargie BA, Legas A, W/Sellassie A, Abuhay H, Angaw DA. *Effects of physical exercise during pregnancy on delivery outcomes: Systematic review and meta-analysis of randomized controlled trials.* PLoS One. 2025 Jul 23;20(7):e0326868. doi:10.1371/journal.pone.0326868. PMID: 40700369. PMCID: PMC12286345.  
**Enlace:** https://pubmed.ncbi.nlm.nih.gov/40700369/

### Puntos clave
- 16 ECA, 3387 mujeres (1704 ejercicio y 1683 control).
- El ejercicio durante el embarazo se asoció con mayor probabilidad de parto vaginal (RR 1,14; IC 95% 1,08–1,21; I² = 25,6%; certeza moderada) y menor de cesárea (RR 0,66; 0,55–0,80; I² = 22,47%; certeza alta).
- Sin asociación significativa con parto instrumental (RR 0,84; 0,70–1,02; certeza moderada).
- Primera fase del parto más corta (WMD −61,30 min; IC 95% −80,63 a −41,97); sin diferencias en segunda fase, peso al nacer ni Apgar.
- Limitaciones: solo ECA en inglés, ejercicio heterogéneo y autoinformado; no específico de entrenamiento de fuerza.

### Lectura para PumpGrid
- Refuerza el mensaje general de beneficio del ejercicio en embarazo, pero no aporta una fórmula de fuerza/series/RIR para la app.
- Mantener cualquier contenido de embarazo como orientación general y derivar a profesional sanitario.

### Limitaciones
- Intervenciones de ejercicio muy heterogéneas, autoinformadas y no centradas en fuerza; baja aplicabilidad a dosis concretas.

---

## 19. Elliott-Sale et al., 2020 — Anticonceptivos orales y rendimiento

**Referencia:** Elliott-Sale KJ, McNulty KL, Ansdell P, Goodall S, Hicks KM, Thomas K, Swinton PA, Dolan E. *The Effects of Oral Contraceptives on Exercise Performance in Women: A Systematic Review and Meta-analysis.* Sports Med. 2020 Oct;50(10):1785–1812. doi:10.1007/s40279-020-01317-5. PMID: 32666247. PMCID: PMC7497464.  
**Enlace:** https://pubmed.ncbi.nlm.nih.gov/32666247/

### Puntos clave
- Revisión sistemática/metaanálisis de 42 estudios y 590 participantes; calidad moderada, baja o muy baja en el 83% y alta en el 17%.
- Entre usuarios de OCP vs mujeres con menstruación natural, la probabilidad de un efecto pequeño favoreciendo a OCP fue efectivamente cero (p < 0,001); la probabilidad de un efecto pequeño a moderado favoreciendo a mujeres con ciclo natural fue variable según el método de comparación.
- Dentro del ciclo de OCP (consumo vs retirada), la probabilidad de un efecto pequeño en cualquier dirección fue casi cero.
- Conclusión: los OCP pueden asociarse a un rendimiento ligeramente inferior en promedio, pero el efecto es trivial/variable; no justifica seguir una guía general; enfoque individualizado; rendimiento consistente a lo largo del ciclo de OCP.

### Lectura para PumpGrid
- Refuerza no hacer ajustes automáticos de cargas/recuperación basados en OCP o en la fase de retirada/consumo.
- Si se registra contexto hormonal, usarlo como información personal opcional y no como predictor determinista.

### Limitaciones
- Heterogeneidad de formulaciones de OCP, calidad variable de los estudios y muestras pequeñas en subgrupos.

---

## Ideas clave transversales (para diseño de PumpGrid)

1. **RIR es una herramienta práctica, no una medida exacta.** Por defecto 1–3 RIR; puede apretarse a 0–1 en aislamientos; fallo no obligatorio. La precisión mejora cerca del fallo y con experiencia/cargas moderadas-altas.
2. **El fallo no da hipertrofia extra relevante si el volumen y el esfuerzo son adecuados, pero cuesta más fatiga, discomfort y peor recuperación/adherencia.** Debe ser una opción del usuario, no el default.
3. **El volumen importa, pero de forma no lineal y músculo-dependiente.** Rango práctico inicial 12–20 series/semana por grupo; los retornos decrecen; tríceps/isquios pueden saturar antes que cuádriceps/bíceps; el volumen indirecto de multiarticulares debe contarse aproximadamente (la ponderación por dominancia va en esa línea).
4. **La recuperación es específica por músculo/parte y por la tarea.** El press de banca al fallo afecta más tiempo al pectoral que al tríceps en el estudio de Ferreira; el patrón de fatiga dentro de la serie cambia la coordinación (Wang). Esto respalda el modelo por partes y la recuperación separada.
5. **La hipertrofia regional y la longitud muscular importan,** pero la evidencia de lengthened partials es más fuerte en gemelo/cuádriceps y mixta en tren superior; no universalizar.
6. **EMG agudo ≠ hipertrofia.** Usar EMG solo como apoyo cualitativo de patrones de activación (p. ej., press banca incluye AD/TB/PM), no para calibrar porcentajes finos.
7. **Las cifras concretas de la app (coeficientes, vidas medias, factores RIR, umbrales de volumen) son heurísticas configurables/calibrables**, no constantes extraídas literalmente de un paper. Documentar esa distinción en UI y docs.
8. **El fallo retrasa la recuperación incluso con volumen igualado** (Morán-Navarro 2017) y la fatiga es mayor con más pérdida de velocidad/menos RIR y cargas bajas (Pareja-Blanco 2019): el castigo de fatiga por RIR bajo está respaldado cualitativamente; queda como mejora fina ponderar más la carga relativa/repeticiones.
9. **El volumen efectivo debe contar el trabajo indirecto de forma fraccional** (Pelland 2026): respalda el volumen ponderado por dominancia; sería bueno mostrar también series efectivas semanales aproximadas por músculo/parte, no solo kg.
10. **Los descansos largos no son un problema para hipertrofia** (Grgic 2017); la app debe permitir personalizarlos y no forzar descansos cortos.
11. **Ciclo menstrual, anticonceptivos y embarazo**: la evidencia poblacional sobre rendimiento es trivial/variable (McNulty 2020; Elliott-Sale 2020; Nolan 2024) o general/beneficiosa pero poco específica de dosis de fuerza (Prevett 2025; Andargie 2025). No usar estas variables para ajustar automáticamente cargas o recuperación; ofrecer contexto opcional, mensajes prudentes y derivar a profesionales.

---

## Mapa con el código actual (para retomar tras compactación)

- `app/src/main/java/eus/christian/myapplication/domain/engine/MuscleActivationEngine.kt`:
  - Los coeficientes de dominancia (pecho 32/68, inclinado 72/28, declinado 22/78; deltoides ×1.2/×0.65; tríceps 0.9, etc.) son **heurísticas propias**, no valores medidos en los papers.
  - Evidencia cualitativa relacionada: Wang 2024 muestra participación y fatiga de PM, AD, TB, PD y BB en press de banca; Tsartsapakis 2026 apoya la heterogeneidad regional y que el músculo no es monolítico; Ferreira 2017 muestra recuperación diferencial pectoral vs tríceps. Pero EMG agudo no equivale a hipertrofia (Tsartsapakis 2026), así que no presentar los porcentajes como mediciones fisiológicas.
  - **Corrección de roles (2026-12-19)**: `tools/muscle_roles.py` promueve sinergistas claros de `STABILIZER` a `SECONDARY` por patrón de movimiento (deltoides/tríceps/pecho en presses y empujes, bíceps en tracciones, isquios/glúteos/cuádriceps en sentadillas, zancadas y peso muerto). En `0025` press de banca plano, deltoides y tríceps quedan `SECONDARY` (coef. 0.5). Catálogo actualizado a `catalogVersion = 8` con `tools/refine_catalog_roles.py` (se añadieron además sinergistas/estabilizadores omitidos en peso muerto y combinaciones de sentadilla/zancada). Si se reimporta el dataset, ambos importadores aplican la misma normalización.
  - **Reparto de deltoides y multiplicadores (2026-12-19)**: `deltoidDistribution` ya no usa el genérico 55/30/15: press de banca/inclinado/declinado usan 70/22/08 (anterior dominante), press sobre cabeza 45/47/08 (lateral/anterior), remos/tracciones 15/25/60, elevaciones laterales 10/80/10, etc. Los patrones de sentadilla/zancada/prensa y peso muerto aplican multiplicadores a cuádriceps/glúteos/isquios cuando son `SECONDARY` (p. ej. cuádriceps ×2.0 en sentadilla, isquios ×1.8 en bisagra de cadera) para que no queden infravalorados frente al músculo primario.
  - **Estiramientos sin estímulo (2026-12-20)**: los 60 ejercicios de estiramiento se clasifican como `ExerciseType.STRETCH` (`isStretch = true`, `tools/exercise_types.py`) y se separan de Fuerza en el desplegable Tipo de la biblioteca. Se excluyen de recuperación, volumen muscular, series efectivas, evolución de fuerza y PRs para que no generen estímulo ni cansancio; la ficha avisa de ello y no muestra porcentajes musculares. Room v6 añade `exercises.isStretch`; catálogo `catalogVersion = 24`.
  - **Integración de free-exercise-db (2026-12-21)**: 330 ejercicios nuevos (catálogo `catalogVersion = 35`, 1.654 en total; 141 estiramientos, 37 de cardio y 25 isométricos), con 330 animaciones WebP de proporción original (hasta 360 px de lado mayor) creadas a partir de los dos JPG de cada ejercicio; los 22 ejercicios del origen sin imágenes se descartaron. Revisión muscular automática validada con las mismas invariantes y licencia Unlicense de free-exercise-db (https://unlicense.org/) en `NOTICE.md` y la pantalla de licencias.
  - **Tipo isométrico (2026-12-21)**: 25 ejercicios de contracción estática (planchas, puentes laterales, levers, planches, handstand, flag, L-sit, V-sit, pinzas, isométricos de cuello y equilibrio) se marcan con `isIsometric = true` y tienen su propio tipo en la biblioteca (`ExerciseType.ISOMETRIC`, `Isométrico`/`Isometrikoa`/`Isometric`), con filtros de grupo muscular y equipo, sin filtro de énfasis; Room v7 añade la columna `isIsometric` (`MIGRATION_6_7`) y el catálogo pasa a `catalogVersion = 35`.
  - **Graduación de coeficientes (2026-12-20)**: la revisión 23 de `tools/exercise_muscle_review.json` sustituyó los coeficientes planos por rol (1,0/0,5/0,25) por coeficientes graduados por músculo/parte y ejercicio en múltiplos de 0,05: PRIMARY 0,70–1,00 (al menos un 1,00 por ejercicio), SECONDARY 0,30–0,65 y STABILIZER 0,10–0,30; dentro de un mismo grupo y rol las cabezas/partes son distintas (p. ej. tríceps largo/lateral/medial según extensión sobre cabeza, pushdown o fondos) y no hay todos los sinergistas/estabilizadores al mismo valor. Se validó con `tools/muscle_review.py`, `CatalogReviewIntegrityTest` y el test de cobertura; siguen siendo estimaciones heurísticas de dominancia. La revisión 24 (2026-12-21, auditoría externa revisada y normalizada, catálogo `catalogVersion = 26`) actualizó 968 ejercicios con subpartes concretas en todos los grupos, más sinergistas y estabilizadores específicos por patrón; se corrigieron los rangos/coeficientes de la auditoría a 0,70–1,00/0,30–0,65/0,10–0,30, se garantizó un PRIMARY a 1,00 y coeficientes distintos por grupo/rol, y se mantuvieron pecho y aductores como primarios en presses de agarre neutro/invertido y sentadilla cossack. La revisión 25 (2026-12-21, extendido adaptado, catálogo `catalogVersion = 27`) incorpora las 9 unidades nuevas (gastrocnemio, sóleo, trapecio medio, pectoral menor, transverso del abdomen, grácil, sartorio, tensor de la fascia lata y elevador de la escápula) y amplía la taxonomía a 68 músculos/unidades, manteniendo las invariantes de rangos, unicidad, PRIMARY 1,00 y cobertura completa con énfasis primario en al menos un ejercicio por unidad.
  - **Recuperación visual**: `feature/recovery/RecoveryVisuals.kt` centraliza la escala de color continua (fatigado→parcial→recuperado, con `t²` en la segunda mitad para que a 90 % aún no se vea verde pleno). `RecoveryEngine.RECOVERED_THRESHOLD = 99.5` y `PARTIAL_THRESHOLD = 60.0` mediante `recoveryStatus()`; un 90 % se muestra como «Parcial». La leyenda del mapa es una barra degradada, no tres puntos fijos.
- `app/src/main/java/eus/christian/myapplication/domain/engine/RecoveryEngine.kt`, `data/repository/RecoveryRepositoryImpl.kt`, `core/database/dao/RecoveryDao.kt`:
  - `rirFactor` y el castigo de fatiga por acercarse al fallo están alineados con Helms 2016, Refalo 2022/2023/2025 y Tsartsapakis 2026. **Ajuste fino (2026-12-19)**: `rirFactor` más estricto (RIR 0 = 1,45), `repFactor` con más peso en repeticiones altas y `loadEffortFactor` para cargas bajas cerca del fallo; aviso en Recuperación si hay ≥3 series RIR 0 en 7 días. RPE/discomfort opcional se ha valorado y queda como mejora futura (RIR + check-in cubren el caso principal; añadirlo exigiría campo/migración y UI propios).
  - La recuperación por subparte y la herencia padre/hijo están alineadas con Ferreira 2017 (recuperación distinta entre músculos sinérgicos) y con la revisión 2026 (diferencias regionales); los tiempos exactos siguen siendo configurables/calibrables.
  - Idea futura respaldada por la evidencia: que el RIR objetivo/real y la carga relativa modulen la fatiga de forma algo más fina (con cargas bajas se justifica acercarse más al fallo; Refalo 2023), y opcionalmente registrar RPE de sesión/discomfort (Refalo 2025) como señal de check-in/deload.
- `app/src/main/java/eus/christian/myapplication/feature/progress/ProgressViewModel.kt`, `core/database/dao/WorkoutDao.kt`, `ProgressScreen.kt`:
  - La tarjeta de volumen por parte muscular implementa la idea de volumen efectivo por músculo/parte y cuenta el trabajo indirecto ponderado, en línea con Schoenfeld 2016/2017/2019 y Tsartsapakis 2026.
  - **Series efectivas (2026-12-19)**: `MuscleEffectiveSetEngine` + `WorkoutDao.getCompletedWorkingSetRows` calculan series directas/indirectas ponderadas por parte para la semana local actual con las mismas participaciones que el volumen; el panel de Progreso muestra totales por parte y directas/indirectas, con referencia orientativa 12–20 series/semana (Pelland 2026).
  - Mejora futura: añadir avisos suaves de rendimientos decrecientes o de volumen alto por grupo/parte, usando 12–20 series/semana como referencia orientativa, nunca como límite duro.
  - La revisión 2026 avisa de que músculos como tríceps/isquios pueden saturar antes que cuádriceps/bíceps; no asumir que más volumen siempre es mejor.
- `app/src/main/java/eus/christian/myapplication/feature/exercises/ExerciseDetailViewModel.kt` y `ExerciseDetailScreen.kt`:
  - La UI muestra % de estímulo relativo y "Dominante", ahora con coeficientes graduados por músculo/parte (revisión 23) para evitar porcentajes planos (p. ej. todas las cabezas del tríceps al 100 %); revisar que el texto deje claro que es una **estimación de dominancia** del ejercicio, no una medición exacta.
- `app/src/test/java/eus/christian/myapplication/MuscleActivationEngineTest.kt`, `RecoveryEngineTest.kt`, `RecoveryFlowTest.kt`:
  - Los tests validan la coherencia interna del modelo heurístico; no son validación clínica. Si se cambian coeficientes o reglas, actualizar tests y notas.

## Fuentes y método de consulta

- PMC: texto completo de Helms 2016 (PMC4961270), Schoenfeld 2019 (PMC6303131), Refalo 2023 (PMC9935748), Refalo 2025 (PMC11832030), Wang 2024 (PMC11534801). Extraído/consultado el 2026-12-19.
- MDPI: texto completo de Tsartsapakis 2026 (https://www.mdpi.com/2411-5142/11/4/454).
- PubMed/Europe PMC: resúmenes de Refalo 2022 (PMID 35658845), Refalo 2023 (PMID 36334240), Ferreira 2017 (PMID 28029681), Schoenfeld 2019 (PMID 30153194), Refalo 2025 (PMID 39960821), Wang 2024 (PMID 39502787), Schoenfeld 2016/2017 (PMID 27805470).
- Segunda tanda (2026-12-19), resúmenes vía API E-utilities de PubMed/NCBI: Morán-Navarro 2017 (PMID 28965198), Zourdos 2016 (PMID 26049792), Pelland 2026 (PMID 41343037), Nolan 2024 (PMID 37755666), Grgic 2017 (PMID 28641044), Pareja-Blanco 2019 (PMID 30836680), McNulty 2020 (PMID 32661839), Prevett 2025 (PMID 40610191), Andargie 2025 (PMID 40700369) y Elliott-Sale 2020 (PMID 32666247). No se accedió al texto completo de estos diez: las notas se basan en los resúmenes estructurados y metadatos de PubMed.
- Carta de Schoenfeld 2016/2017: texto completo accesible vía ResearchGate/copia del autor (enlace de ResearchGate aportado por el usuario); contexto de la crítica en Arruda et al. 2016 (doi:10.1080/02640414.2016.1243799).
- Para detalles bibliográficos se usó Crossref/OpenAlex y la API E-utilities de NCBI.
