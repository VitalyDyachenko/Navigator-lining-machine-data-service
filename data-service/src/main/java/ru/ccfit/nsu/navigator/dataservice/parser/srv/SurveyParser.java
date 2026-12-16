package ru.ccfit.nsu.navigator.dataservice.parser.srv;

import org.springframework.stereotype.Component;
import ru.ccfit.nsu.navigator.dataservice.exception.parsing.SrvParsingException;
import ru.ccfit.nsu.navigator.dataservice.parser.common.BinaryReader;
import ru.ccfit.nsu.navigator.dataservice.parser.common.GeoCoordinateParser;
import ru.ccfit.nsu.navigator.dataservice.parser.common.MarkerParser;
import ru.ccfit.nsu.navigator.dataservice.parser.common.model.marker.MarkerData;
import ru.ccfit.nsu.navigator.dataservice.parser.srv.model.SrvHeader;
import ru.ccfit.nsu.navigator.dataservice.parser.srv.model.SrvSurvey;
import ru.ccfit.nsu.navigator.dataservice.parser.srv.model.SrvVpiData;
import ru.ccfit.nsu.navigator.dataservice.parser.srv.model.rfid.SrvRfid;
import ru.ccfit.nsu.navigator.dataservice.parser.srv.model.vpiH.SrvVpiHeader;

import java.util.List;
import java.util.Map;

// Разбор двоичного файла съёмки SRV
@Component
public class SurveyParser {

    public SrvSurvey parse(byte[] fileData) {
        BinaryReader reader = new BinaryReader(fileData, SrvParsingException::new);

        // Заголовок съёмки tsHEADER_SURVEY
        SrvHeader header = new SrvHeaderParser().parse(reader);

        // Счётчики объектов ВПИ tsVPI_H
        SrvVpiHeader vpiHeader = header.vpi();

        // Данные каналов tsDATA.Buff по MaskCH и CntSTEP
        Map<Integer, byte[]> channelData =
                new SrvChannelDataParser().parse(reader, header);

        // Маркеры съёмки tsMARKER
        List<MarkerData> markers = new MarkerParser().parse(
                reader,
                header.markerCount(),
                header.stepCount()
        );

        // Метки RFID tsRFID
        List<SrvRfid> rfids = new SrvRfidParser().parse(
                reader,
                header.rfidCount()
        );

        // Внешние данные вагона-путеизмерителя tsVPI_D
        SrvVpiDataParser vpiParser = new SrvVpiDataParser();

        SrvVpiData vpiData = new SrvVpiData(
                vpiParser.parseFragment(reader, vpiHeader.fragmentCount()),
                vpiParser.parsePosts(reader, vpiHeader.postCount()),
                vpiParser.parseSwitches(reader, vpiHeader.switchCount()),
                vpiParser.parseBuilds(reader, vpiHeader.buildCount()),
                vpiParser.parseSpeeds(reader, vpiHeader.speedCount()),
                vpiParser.parseThreads(reader, vpiHeader.threadCount()),
                vpiParser.parseElevations(reader, vpiHeader.elevationCount()),
                vpiParser.parseCurves(reader, vpiHeader.curveCount()),
                vpiParser.parseDefects(reader, vpiHeader.defectCount()),
                vpiParser.parseGabarits(reader, vpiHeader.gabaritCount()),
                new GeoCoordinateParser().parse(reader, vpiHeader.geoCoordCount())
        );

        if (reader.remaining() != 0) {
            throw new SrvParsingException("Unexpected trailing data at offset " + reader.position());
        }

        return new SrvSurvey(
                header,
                channelData,
                markers,
                rfids,
                vpiData
        );
    }
}